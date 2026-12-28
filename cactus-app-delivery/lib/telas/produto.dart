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

  @override
  Widget build(BuildContext context) {
    final api = widget.estado.api;
    return Scaffold(
      appBar: AppBar(),
      body: Carregar(
        busca: () async => Produto.de(await api.get('${api.vitrine}/produtos/${widget.id}')),
        tela: (Produto p) {
          final v =
              p.variantes.where((v) => v.id == _variante).firstOrNull ??
              p.variantes.where((v) => v.disponivel).firstOrNull;
          return ListView(
            padding: const EdgeInsets.all(16),
            children: [
              if (p.imagens.isNotEmpty)
                SizedBox(
                  height: 280,
                  child: PageView(children: [for (final i in p.imagens) Imagem(api.url('${api.vitrine}/imagens/$i'))]),
                ),
              const SizedBox(height: 12),
              Text(p.nome, style: Theme.of(context).textTheme.headlineSmall),
              if (v != null) Text(moeda(v.preco), style: Theme.of(context).textTheme.titleLarge),
              if (p.descricao != null) Padding(padding: const EdgeInsets.only(top: 8), child: Text(p.descricao!)),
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
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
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
                ],
              ),
              BotaoAcao(
                v == null || !v.disponivel ? 'Indisponível' : 'Adicionar ${moeda(v.preco * _qtd)}',
                v == null || !v.disponivel
                    ? null
                    : () async {
                        await widget.estado.adicionar(v.id, _qtd);
                        if (context.mounted) {
                          avisar(context, 'Adicionado ao carrinho.');
                          Navigator.pop(context);
                        }
                      },
              ),
            ],
          );
        },
      ),
    );
  }
}
