import 'package:flutter/material.dart';

import '../api.dart';
import '../estado.dart';
import '../util.dart';
import '../widgets.dart';
import 'checkout.dart';

class TelaCarrinho extends StatelessWidget {
  const TelaCarrinho(this.estado, {super.key});
  final Estado estado;

  Future<void> _alterar(BuildContext context, Future<void> Function() acao) async {
    try {
      await acao();
    } on ApiException catch (e) {
      if (context.mounted) avisar(context, e.mensagem);
    }
  }

  @override
  Widget build(BuildContext context) => Carregar(
    busca: () async {
      await estado.atualizarLoja();
      await estado.atualizarCarrinho();
    },
    tela: (_) => ListenableBuilder(
      listenable: estado,
      builder: (context, _) {
        final c = estado.carrinho;
        if (c == null || c.itens.isEmpty) {
          return const Aviso(icone: Icons.shopping_cart_outlined, texto: 'Seu carrinho está vazio.');
        }
        final falta = estado.loja?.falta(c.total) ?? 0;
        return ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.all(12),
          children: [
            FaixaFechada(estado),
            for (final i in c.itens)
              ListTile(
                title: Text(i.nome),
                subtitle: Text(
                  '${i.detalhe.isEmpty ? '' : '${i.detalhe}\n'}${moeda(i.precoUnitario)} · ${moeda(i.total)}',
                ),
                trailing: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    IconButton(
                      tooltip: 'Menos',
                      onPressed: () => _alterar(context, () => estado.alterar(i, i.quantidade - 1)),
                      icon: Icon(i.quantidade > 1 ? Icons.remove : Icons.delete_outline),
                    ),
                    Text(quantidade(i.quantidade)),
                    IconButton(
                      tooltip: 'Mais',
                      onPressed: () => _alterar(context, () => estado.alterar(i, i.quantidade + 1)),
                      icon: const Icon(Icons.add),
                    ),
                  ],
                ),
              ),
            TextFormField(
              initialValue: estado.cupom,
              textCapitalization: TextCapitalization.characters,
              maxLength: 30,
              decoration: const InputDecoration(
                labelText: 'Cupom de desconto',
                helperText: 'Conferido ao confirmar o pedido',
                counterText: '',
              ),
              onChanged: (t) => estado.cupom = t.trim().toUpperCase(),
            ),
            ListTile(title: const Text('Subtotal'), trailing: Text(moeda(c.total))),
            if (c.descontoCombos > 0)
              ListTile(title: Text(c.combos.join(', ')), trailing: Text('-${moeda(c.descontoCombos)}')),
            if (falta > 0)
              Text(
                'Pedido mínimo de ${moeda(estado.loja!.pedidoMinimo)}: faltam ${moeda(falta)}.',
                textAlign: TextAlign.center,
                style: TextStyle(color: Theme.of(context).colorScheme.error),
              ),
            FilledButton(
              onPressed: estado.fechada || falta > 0 ? null : () => abrir(context, TelaCheckout(estado)),
              child: Text(estado.fechada ? 'Loja fechada' : 'Continuar'),
            ),
          ],
        );
      },
    ),
  );
}
