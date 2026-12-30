import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import 'api.dart';
import 'models.dart';
import 'push.dart';

/// Onde ficam os tokens (carrinho, pedido e sessão do cliente).
abstract class Cofre {
  Future<String?> ler(String chave);
  Future<void> gravar(String chave, String? valor);
}

class CofreSeguro implements Cofre {
  static const _s = FlutterSecureStorage();
  @override
  Future<String?> ler(String chave) => _s.read(key: chave);
  @override
  Future<void> gravar(String chave, String? valor) => _s.write(key: chave, value: valor);
}

class Estado extends ChangeNotifier {
  Estado(this.api, this.cofre, {ProvedorPush? provedor}) : push = Push(api, cofre, provedor ?? provedorPadrao());
  final Api api;
  final Cofre cofre;
  final Push push;

  Carrinho? carrinho;
  String? sessao;
  String cupom = '';

  /// Produtos marcados com o coração; ficam só neste aparelho.
  Set<int> favoritos = {};

  /// Token do último pedido feito neste aparelho (acompanhar e pagar sem login).
  String? tokenPedido;
  Loja? loja;
  bool get fechada => loja?.aberta == false;

  int get itens => carrinho?.itens.length ?? 0;

  Future<void> iniciar() async {
    sessao = await cofre.ler('sessao');
    tokenPedido = await cofre.ler('pedido');
    favoritos = {for (final id in (await cofre.ler('favoritos') ?? '').split(',')) ?int.tryParse(id)};
    push.registrar(sessao).ignore();
    try {
      await atualizarLoja();
      await atualizarCarrinho();
    } on ApiException {
      // offline na abertura: o carrinho é relido quando a tela dele abrir
    }
    notifyListeners();
  }

  Future<void> alternarFavorito(int produtoId) async {
    if (!favoritos.remove(produtoId)) favoritos.add(produtoId);
    notifyListeners();
    await cofre.gravar('favoritos', favoritos.join(','));
  }

  /// Relê os dados da loja (aberta/fechada muda ao longo do dia).
  Future<void> atualizarLoja() async {
    loja = Loja.de(await api.get(api.vitrine));
    notifyListeners();
  }

  /// Relê o carrinho salvo; descarta o que expirou ou já virou pedido.
  Future<void> atualizarCarrinho() async {
    final token = carrinho?.token ?? await cofre.ler('carrinho');
    if (token == null) return;
    try {
      final c = Carrinho.de(await api.get('/carrinhos/$token'));
      carrinho = c.aberto ? c : null;
    } on ApiException catch (e) {
      if (e.status != 404) rethrow;
      carrinho = null;
    }
    if (carrinho == null) await cofre.gravar('carrinho', null);
    notifyListeners();
  }

  Future<String> _abrirCarrinho() async {
    await atualizarCarrinho();
    if (carrinho != null) return carrinho!.token;
    if (loja == null) await atualizarLoja();
    carrinho = Carrinho.de(await api.post('/carrinhos', corpo: {'lojaId': loja!.id}));
    await cofre.gravar('carrinho', carrinho!.token);
    return carrinho!.token;
  }

  Future<void> adicionar(int varianteId, num qtd, {List<int> opcoes = const [], String observacao = ''}) async {
    final token = await _abrirCarrinho();
    // item com opções ou observação é sempre uma linha nova; só itens simples somam quantidade
    final simples = opcoes.isEmpty && observacao.isEmpty;
    final atual = simples
        ? carrinho!.itens.where((i) => i.varianteId == varianteId && i.detalhe.isEmpty).firstOrNull
        : null;
    if (atual != null) {
      await api.put('/carrinhos/$token/itens/${atual.id}', {'quantidade': atual.quantidade + qtd});
    } else {
      await api.post(
        '/carrinhos/$token/itens',
        corpo: {
          'varianteProdutoLojaId': varianteId,
          'quantidade': qtd,
          if (opcoes.isNotEmpty) 'opcoes': opcoes,
          if (observacao.isNotEmpty) 'observacao': observacao,
        },
        sessao: sessao,
      );
    }
    await atualizarCarrinho();
  }

  Future<void> alterar(ItemCarrinho item, num qtd) async {
    final caminho = '/carrinhos/${carrinho!.token}/itens/${item.id}';
    qtd > 0 ? await api.put(caminho, {'quantidade': qtd}) : await api.delete(caminho);
    await atualizarCarrinho();
  }

  /// Fecha o pedido; em PIX (padrão) já gera a cobrança. Devolve o token do pedido.
  Future<String> finalizar(Map<String, dynamic> dados) async {
    final token = carrinho!.token;
    final forma = dados['formaPagamento'] ?? 'PIX';
    try {
      await api.post(
        '/carrinhos/$token/finalizar-compra',
        corpo: {...dados, 'formaPagamento': forma, 'cupom': cupom.isEmpty ? null : cupom},
      );
    } on ApiException catch (e) {
      // sem resposta (ou 409 ao insistir) o pedido pode já existir: conferir antes de acusar erro
      if (!(e.offline || e.status == 409) || !await _virouPedido(token)) rethrow;
    }
    tokenPedido = token;
    carrinho = null;
    cupom = '';
    await cofre.gravar('pedido', token);
    await cofre.gravar('carrinho', null);
    notifyListeners();
    push.acompanhar(token).ignore();
    if (forma != 'PIX') return token; // na entrega: nada a cobrar agora
    try {
      await api.post(
        '/carrinhos/$token/pagamento',
        corpo: {'formaPagamento': 'PIX'},
        idempotencia: 'inicio-$token-PIX',
      );
    } on ApiException {
      // o pedido já existe; a tela de pagamento oferece gerar o PIX de novo
    }
    return token;
  }

  Future<bool> _virouPedido(String token) async {
    try {
      return !Carrinho.de(await api.get('/carrinhos/$token')).aberto;
    } on ApiException {
      return false;
    }
  }

  /// Repete um pedido. Devolve os itens que o cliente precisa escolher à mão (sumiu, esgotou ou mudou).
  Future<List<String>> repetir(List<dynamic> itensPedido) async {
    final faltaram = <String>[];
    for (final i in itensPedido) {
      try {
        final p = Produto.de(await api.get('${api.vitrine}/produtos/${i['produtoId']}'));
        final variante = p.variantes.where((v) => v.id == i['varianteId'] && v.disponivel).firstOrNull;
        if (variante == null) {
          faltaram.add('${i['nome']}');
          continue;
        }
        // opção que saiu do cardápio ou grupo obrigatório novo: o servidor recusa e o item vai para "faltaram"
        await adicionar(
          variante.id,
          i['quantidade'] as num,
          opcoes: [for (final o in i['opcoes'] ?? []) o['opcaoId'] as int],
          observacao: i['observacao'] ?? '',
        );
      } on ApiException catch (e) {
        if (e.offline) rethrow;
        faltaram.add('${i['nome']}');
      }
    }
    return faltaram;
  }

  Future<void> entrar(String email, String codigo) async {
    final r = await api.post('${api.vitrine}/acesso/codigo', corpo: {'email': email, 'codigo': codigo});
    sessao = r['sessao'];
    await cofre.gravar('sessao', sessao);
    push.registrar(sessao).ignore(); // liga o aparelho ao cliente
    notifyListeners();
  }

  Future<void> esquecerSessao() async {
    sessao = null;
    await cofre.gravar('sessao', null);
    notifyListeners();
  }

  /// GET da área do cliente; sessão vencida (o servidor responde 422) volta a pedir a identificação.
  Future<dynamic> conta(String caminho) async {
    try {
      return await api.get('${api.vitrine}/$caminho', sessao: sessao);
    } on ApiException catch (e) {
      if (const [401, 403, 422].contains(e.status)) await esquecerSessao();
      rethrow;
    }
  }

  Future<void> sair() async {
    try {
      await api.post('${api.vitrine}/sair', sessao: sessao);
    } on ApiException catch (e) {
      if (e.offline) rethrow;
    }
    await _desligarConta();
  }

  Future<void> excluirConta() async {
    await api.delete('${api.vitrine}/minha-conta', sessao: sessao);
    // nada do comprador fica no aparelho: o carrinho guarda e-mail e o token do pedido abre o acompanhamento
    tokenPedido = null;
    carrinho = null;
    cupom = '';
    favoritos = {};
    await cofre.gravar('favoritos', null);
    await cofre.gravar('pedido', null);
    await cofre.gravar('carrinho', null);
    await _desligarConta();
  }

  Future<void> _desligarConta() async {
    await push.desligar();
    await esquecerSessao();
    push.registrar(null).ignore(); // volta como aparelho anônimo
  }
}
