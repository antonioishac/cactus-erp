import 'package:flutter/material.dart';

import '../estado.dart';
import '../models.dart';
import '../util.dart';
import '../widgets.dart';

class TelaProduto extends StatefulWidget {
  const TelaProduto(this.estado, this.id, {super.key});
  final Estado estado;
  final int id;

  @override
  State<TelaProduto> createState() => _TelaProdutoState();
}

class _TelaProdutoState extends State<TelaProduto> {
  int? _variante;
  int _qtd = 1;
  final Set<int> _marcadas = {};
  final _observacao = TextEditingController();

  @override
  void dispose() {
    _observacao.dispose();
    super.dispose();
  }

  Future<(Produto, List<GrupoOpcao>)> _buscar() async {
    final api = widget.estado.api, base = '${api.vitrine}/produtos/${widget.id}';
    final r = await Future.wait([api.get(base), api.get('$base/opcoes')]);
    return (Produto.de(r[0]), [for (final g in r[1]) GrupoOpcao.de(g)]);
  }

  void _marcar(GrupoOpcao g, int id) => setState(() {
    if (_marcadas.remove(id)) return;
    if (g.max == 1) _marcadas.removeAll(g.opcoes.map((o) => o.id));
    if (g.escolhidas(_marcadas).length < g.max) _marcadas.add(id);
  });

  @override
  Widget build(BuildContext context) {
    final api = widget.estado.api;
    return Scaffold(
      appBar: AppBar(
        actions: [
          ListenableBuilder(
            listenable: widget.estado,
            builder: (context, _) {
              final marcado = widget.estado.favoritos.contains(widget.id);
              return IconButton(
                tooltip: marcado ? 'Tirar dos favoritos' : 'Favoritar',
                icon: Icon(marcado ? Icons.favorite : Icons.favorite_border),
                onPressed: () => widget.estado.alternarFavorito(widget.id),
              );
            },
          ),
        ],
      ),
      body: Carregar(
        busca: _buscar,
        tela: ((Produto, List<GrupoOpcao>) d) {
          final (p, grupos) = d;
          final extra = grupos.fold<num>(0, (s, g) => s + g.acrescimo(_marcadas));
          final faltando = grupos.where((g) => g.escolhidas(_marcadas).length < g.min).firstOrNull;
          final v =
              p.variantes.where((v) => v.id == _variante).firstOrNull ??
              p.variantes.where((v) => v.disponivel).firstOrNull;
          final conteudo = ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (p.imagens.isNotEmpty)
                SizedBox(
                  height: 280,
                  child: PageView(children: [for (final i in p.imagens) Imagem(api.url('${api.vitrine}/imagens/$i'))]),
                ),
              const SizedBox(height: 12),
              Text(p.nome, style: Theme.of(context).textTheme.headlineSmall),
              if (v != null) Text(moeda(v.preco + extra), style: Theme.of(context).textTheme.titleLarge),
              if (p.variantes.length > 1)
                Wrap(
                  spacing: 8,
                  children: [
                    for (final o in p.variantes)
                      ChoiceChip(
                        label: Text(o.nome.isEmpty ? o.sku : o.nome),
                        selected: o.id == v?.id,
                        onSelected: o.disponivel ? (_) => setState(() => _variante = o.id) : null,
                      ),
                  ],
                ),
              for (final g in grupos) ...[
                const SizedBox(height: 12),
                Text(g.nome, style: Theme.of(context).textTheme.titleMedium),
                Text(g.regra),
                Wrap(
                  spacing: 8,
                  children: [
                    for (final o in g.opcoes)
                      FilterChip(
                        label: Text(o.preco > 0 ? '${o.nome} +${moeda(o.preco)}' : o.nome),
                        selected: _marcadas.contains(o.id),
                        onSelected: (_) => _marcar(g, o.id),
                      ),
                  ],
                ),
              ],
              TextField(
                controller: _observacao,
                maxLength: 200,
                decoration: const InputDecoration(labelText: 'Observação (opcional)', hintText: 'Ex.: sem cebola'),
              ),
              if (p.descricao != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(p.descricao!)),
            ],
          );
          // quantidade e botão fixos: a descrição longa não os esconde
          return Column(
            children: [
              Expanded(child: conteudo),
              Material(
                elevation: 8,
                child: SafeArea(
                  top: false,
                  child: Padding(
                    padding: const EdgeInsets.fromLTRB(8, 8, 16, 8),
                    child: Row(
                      children: [
                        IconButton(
                          tooltip: 'Menos',
                          onPressed: _qtd > 1 ? () => setState(() => _qtd--) : null,
                          icon: const Icon(Icons.remove_circle_outline),
                        ),
                        Text('$_qtd'),
                        IconButton(
                          tooltip: 'Mais',
                          onPressed: () => setState(() => _qtd++),
                          icon: const Icon(Icons.add_circle_outline),
                        ),
                        const SizedBox(width: 8),
                        Expanded(
                          child: BotaoAcao(
                            v == null || !v.disponivel
                                ? 'Indisponível'
                                : faltando != null
                                ? 'Escolha: ${faltando.nome}'
                                : 'Adicionar ${moeda((v.preco + extra) * _qtd)}',
                            v == null || !v.disponivel || faltando != null
                                ? null
                                : () async {
                                    await widget.estado.adicionar(
                                      v.id,
                                      _qtd,
                                      opcoes: [for (final g in grupos) ...g.escolhidas(_marcadas).map((o) => o.id)],
                                      observacao: _observacao.text.trim(),
                                    );
                                    if (context.mounted) {
                                      avisar(context, 'Adicionado ao carrinho.');
                                      Navigator.pop(context);
                                    }
                                  },
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ],
          );
        },
      ),
    );
  }
}
