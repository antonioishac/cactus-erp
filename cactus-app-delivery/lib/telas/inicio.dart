import 'package:flutter/material.dart';

import '../api.dart';
import '../estado.dart';
import '../models.dart';
import '../util.dart';
import '../widgets.dart';
import 'favoritos.dart';
import 'produto.dart';

class TelaInicio extends StatefulWidget {
  const TelaInicio(this.estado, {super.key, this.categoria});
  final Estado estado;

  /// Categoria já filtrada ao abrir (destino de notificação).
  final int? categoria;

  @override
  State<TelaInicio> createState() => _TelaInicioState();
}

class _TelaInicioState extends State<TelaInicio> {
  String _busca = '';
  late int? _categoria = widget.categoria;
  int _tamanho = 30;

  Future<List<dynamic>> _carregar() {
    final api = widget.estado.api, v = api.vitrine;
    final q = Uri(
      queryParameters: {
        'size': '$_tamanho',
        if (_busca.isNotEmpty) 'busca': _busca,
        if (_categoria != null) 'categoriaId': '$_categoria',
      },
    ).query;
    // aberta/fechada é só aviso aqui: falha não derruba o cardápio
    widget.estado.atualizarLoja().ignore();
    return Future.wait([
      api.get('$v/produtos?$q'),
      api.get('$v/categorias'),
      api.get('$v/promocoes'),
      api.get('$v/banners'),
      api.get('$v/ofertas').catchError((_) => [], test: (e) => e is ApiException),
      api.get('$v/produtos/mais-vendidos?limite=8').catchError((_) => [], test: (e) => e is ApiException),
    ]);
  }

  @override
  Widget build(BuildContext context) => Column(
    children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(12, 8, 12, 0),
        child: TextField(
          textInputAction: TextInputAction.search,
          decoration: InputDecoration(
            prefixIcon: const Icon(Icons.search),
            hintText: 'Buscar produtos',
            suffixIcon: IconButton(
              tooltip: 'Favoritos',
              icon: const Icon(Icons.favorite_border),
              onPressed: () => abrir(context, TelaFavoritos(widget.estado)),
            ),
          ),
          onSubmitted: (t) => setState(() => _busca = t.trim()),
        ),
      ),
      Expanded(
        child: Carregar(key: ValueKey('$_busca|$_categoria|$_tamanho'), busca: _carregar, tela: _lista),
      ),
    ],
  );

  Widget _oferta(dynamic o) {
    if (o['tipo'] == 'HORARIO') {
      final hora = o['horaInicio'] == null
          ? ''
          : 'das ${'${o['horaInicio']}'.substring(0, 5)} às ${'${o['horaFim']}'.substring(0, 5)}';
      return ListTile(
        dense: true,
        leading: const Icon(Icons.schedule),
        title: Text('${o['nome']}: ${quantidade(o['descontoPercentual'])}% de desconto'),
        subtitle: Text(o['ativaAgora'] == true ? 'Valendo agora $hora' : 'Fique de olho $hora'),
      );
    }
    final itens = o['itens'] as List;
    return ListTile(
      leading: const Icon(Icons.fastfood),
      title: Text('${o['nome']} por ${moeda(o['precoCombo'])}'),
      subtitle: Text(
        '${itens.map((i) => '${i['quantidade']}x ${i['nome']}').join(' + ')} (de ${moeda(o['precoNormal'])})',
      ),
      trailing: IconButton(
        tooltip: 'Adicionar combo',
        icon: const Icon(Icons.add_shopping_cart),
        onPressed: () => _adicionarCombo(itens),
      ),
    );
  }

  Future<void> _adicionarCombo(List<dynamic> itens) async {
    try {
      for (final i in itens.where((i) => i['exigeOpcao'] != true)) {
        await widget.estado.adicionar(i['varianteId'], i['quantidade']);
      }
      if (!mounted) return;
      final comOpcao = itens.where((i) => i['exigeOpcao'] == true).toList();
      if (comOpcao.isEmpty) {
        avisar(context, 'Combo no carrinho.');
        return;
      }
      avisar(context, 'Escolha as opções; o desconto do combo entra no carrinho.');
      // empilha ao contrário: a tela do primeiro item fica por cima
      for (final i in comOpcao.reversed) {
        abrir(context, TelaProduto(widget.estado, i['produtoId']));
      }
    } on ApiException catch (e) {
      if (mounted) avisar(context, e.mensagem);
    }
  }

  Widget _lista(List<dynamic> d) {
    final [pagina, categorias, promocoes, banners, ofertas, vendidos] = d;
    final api = widget.estado.api;
    final produtos = [for (final p in pagina['conteudo']) Produto.de(p)];
    final filtrando = _busca.isNotEmpty || _categoria != null;
    // loja sem venda ainda: o servidor devolve em ordem de nome, o que não é "mais pedido"
    final pedidos = [for (final p in vendidos) Produto.de(p)].where((p) => p.vendidos > 0 && p.disponivel).take(4).toList();
    return ListView(
      physics: const AlwaysScrollableScrollPhysics(),
      children: [
        FaixaFechada(widget.estado),
        if (!filtrando && (banners as List).isNotEmpty)
          SizedBox(
            height: 160,
            child: PageView(
              children: [
                for (final b in banners)
                  Card(
                    clipBehavior: Clip.antiAlias,
                    child: b['temImagem'] == true
                        ? Imagem(api.url('${api.vitrine}/banners/${b['id']}/imagem'))
                        : Center(child: Text('${b['titulo']}', style: Theme.of(context).textTheme.titleLarge)),
                  ),
              ],
            ),
          ),
        if ((categorias as List).isNotEmpty)
          SingleChildScrollView(
            scrollDirection: Axis.horizontal,
            padding: const EdgeInsets.all(8),
            child: Row(
              children: [
                for (final c in categorias)
                  Padding(
                    padding: const EdgeInsets.symmetric(horizontal: 4),
                    child: FilterChip(
                      label: Text(c['nome']),
                      selected: _categoria == c['id'],
                      onSelected: (s) => setState(() => _categoria = s ? c['id'] : null),
                    ),
                  ),
              ],
            ),
          ),
        if (!filtrando)
          for (final p in promocoes)
            ListTile(
              dense: true,
              leading: const Icon(Icons.local_offer),
              title: Text(
                '${p['tipo'] == 'PERCENTUAL' ? '${quantidade(p['valor'])}%' : moeda(p['valor'])} de desconto'
                '${p['escopoNome'] == null ? '' : ' em ${p['escopoNome']}'}',
              ),
              subtitle: p['valorMinimo'] == null ? null : Text('Pedido mínimo ${moeda(p['valorMinimo'])}'),
            ),
        if (!filtrando)
          for (final o in ofertas) _oferta(o),
        if (!filtrando && pedidos.isNotEmpty) ...[
          const _Titulo('Mais pedidos'),
          for (final p in pedidos)
            ListaProduto(widget.estado, p, aoTocar: () => abrir(context, TelaProduto(widget.estado, p.id))),
          const _Titulo('Cardápio'),
        ],
        if (produtos.isEmpty)
          const Padding(
            padding: EdgeInsets.all(48),
            child: Text('Nenhum produto encontrado.', textAlign: TextAlign.center),
          ),
        for (final p in produtos)
          ListaProduto(widget.estado, p, aoTocar: () => abrir(context, TelaProduto(widget.estado, p.id))),
        if (pagina['ultimaPagina'] == false && _tamanho < 90)
          TextButton(onPressed: () => setState(() => _tamanho += 30), child: const Text('Ver mais')),
      ],
    );
  }
}

class _Titulo extends StatelessWidget {
  const _Titulo(this.texto);
  final String texto;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.fromLTRB(16, 12, 16, 0),
    child: Text(texto, style: Theme.of(context).textTheme.titleMedium),
  );
}
