import 'package:flutter/foundation.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import 'api.dart';
import 'models.dart';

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
  Estado(this.api, this.cofre);
  final Api api;
  final Cofre cofre;

  Carrinho? carrinho;
  String? sessao;
  String cupom = '';

  /// Token do último pedido feito neste aparelho (acompanhar e pagar sem login).
  String? tokenPedido;
  int? _lojaId;

  int get itens => carrinho?.itens.length ?? 0;

  Future<void> iniciar() async {
    sessao = await cofre.ler('sessao');
    tokenPedido = await cofre.ler('pedido');
    try {
      await atualizarCarrinho();
    } on ApiException {
      // offline na abertura: o carrinho é relido quando a tela dele abrir
    }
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
    _lojaId ??= (await api.get(api.vitrine))['id'] as int;
    carrinho = Carrinho.de(await api.post('/carrinhos', corpo: {'lojaId': _lojaId}));
    await cofre.gravar('carrinho', carrinho!.token);
    return carrinho!.token;
  }

  Future<void> adicionar(int varianteId, num qtd) async {
    final token = await _abrirCarrinho();
    final atual = carrinho!.itens.where((i) => i.varianteId == varianteId).firstOrNull;
    if (atual != null) {
      await api.put('/carrinhos/$token/itens/${atual.id}', {'quantidade': atual.quantidade + qtd});
    } else {
      await api.post('/carrinhos/$token/itens', corpo: {'varianteProdutoLojaId': varianteId, 'quantidade': qtd});
    }
    await atualizarCarrinho();
  }

  Future<void> alterar(ItemCarrinho item, num qtd) async {
    final caminho = '/carrinhos/${carrinho!.token}/itens/${item.id}';
    qtd > 0 ? await api.put(caminho, {'quantidade': qtd}) : await api.delete(caminho);
    await atualizarCarrinho();
  }

  /// Fecha o pedido em PIX e gera a cobrança. Devolve o token do pedido.
  Future<String> finalizar(Map<String, dynamic> dados) async {
    final token = carrinho!.token;
    await api.post(
      '/carrinhos/$token/finalizar-compra',
      corpo: {...dados, 'formaPagamento': 'PIX', 'cupom': cupom.isEmpty ? null : cupom},
    );
    tokenPedido = token;
    carrinho = null;
    cupom = '';
    await cofre.gravar('pedido', token);
    await cofre.gravar('carrinho', null);
    notifyListeners();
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

  /// Repete um pedido. Devolve os itens que o cliente precisa escolher à mão (sumiu ou tem várias opções).
  Future<List<String>> repetir(List<dynamic> itensPedido) async {
    final faltaram = <String>[];
    for (final i in itensPedido) {
      try {
        final p = Produto.de(await api.get('${api.vitrine}/produtos/${i['produtoId']}'));
        // O pedido não informa a variante: só repete sozinho quando não há dúvida.
        if (p.variantes.length != 1 || !p.variantes.single.disponivel) {
          faltaram.add('${i['nome']}');
          continue;
        }
        await adicionar(p.variantes.single.id, i['quantidade'] as num);
      } on ApiException catch (e) {
        if (e.offline) rethrow;
        faltaram.add('${i['nome']}');
      }
    }
    return faltaram;
  }

  Future<void> entrar(String token) async {
    final r = await api.post('${api.vitrine}/acesso/confirmar', corpo: {'token': token});
    sessao = r['sessao'];
    await cofre.gravar('sessao', sessao);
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
    await esquecerSessao();
  }

  Future<void> excluirConta() async {
    await api.delete('${api.vitrine}/minha-conta', sessao: sessao);
    await esquecerSessao();
  }
}
