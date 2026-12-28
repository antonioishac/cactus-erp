import 'package:flutter/material.dart';

import '../estado.dart';
import '../models.dart';
import '../util.dart';
import '../widgets.dart';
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
    ]);
  }

  @override
  Widget build(BuildContext context) => Column(
    children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(12, 8, 12, 0),
        child: TextField(
          textInputAction: TextInputAction.search,
          decoration: const InputDecoration(prefixIcon: Icon(Icons.search), hintText: 'Buscar produtos'),
          onSubmitted: (t) => setState(() => _busca = t.trim()),
        ),
      ),
      Expanded(
        child: Carregar(key: ValueKey('$_busca|$_categoria|$_tamanho'), busca: _carregar, tela: _lista),
      ),
    ],
  );

  Widget _lista(List<dynamic> d) {
    final [pagina, categorias, promocoes, banners] = d;
    final api = widget.estado.api;
    final produtos = [for (final p in pagina['conteudo']) Produto.de(p)];
    final filtrando = _busca.isNotEmpty || _categoria != null;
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
        if (produtos.isEmpty)
          const Padding(
            padding: EdgeInsets.all(48),
            child: Text('Nenhum produto encontrado.', textAlign: TextAlign.center),
          ),
        for (final p in produtos)
          ListTile(
            leading: Imagem(
              p.imagens.isEmpty ? null : api.url('${api.vitrine}/imagens/${p.imagens.first}'),
              tamanho: 56,
            ),
            title: Text(p.nome),
            subtitle: Text(p.disponivel ? moeda(p.preco) : 'Indisponível'),
            trailing: const Icon(Icons.chevron_right),
            onTap: () => abrir(context, TelaProduto(widget.estado, p.id)),
          ),
        if (pagina['ultimaPagina'] == false && _tamanho < 90)
          TextButton(onPressed: () => setState(() => _tamanho += 30), child: const Text('Ver mais')),
      ],
    );
  }
}
