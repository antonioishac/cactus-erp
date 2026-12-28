import 'package:flutter/material.dart';

import '../estado.dart';
import '../models.dart';
import '../util.dart';
import '../widgets.dart';
import 'pagamento.dart';
import 'perfil.dart';

class TelaPedidos extends StatelessWidget {
  const TelaPedidos(this.estado, {super.key, required this.irParaCarrinho});
  final Estado estado;
  final VoidCallback irParaCarrinho;

  Future<List<dynamic>> _buscar() async => (await estado.conta('meus-pedidos?size=30'))['conteudo'];

  @override
  Widget build(BuildContext context) => Column(
    children: [
      if (estado.tokenPedido != null)
        ListTile(
          leading: const Icon(Icons.delivery_dining),
          title: const Text('Acompanhar o último pedido deste aparelho'),
          onTap: () => abrir(context, TelaPagamento(estado, estado.tokenPedido!)),
        ),
      Expanded(
        child: estado.sessao == null
            ? Identificacao(estado)
            : Carregar(
                busca: _buscar,
                vazio: 'Você ainda não tem pedidos.',
                tela: (pedidos) => ListView(
                  physics: const AlwaysScrollableScrollPhysics(),
                  children: [
                    for (final p in pedidos)
                      Card(
                        child: Padding(
                          padding: const EdgeInsets.all(12),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              Text(
                                'Pedido ${p['id']} · ${statusPedido(p)}',
                                style: Theme.of(context).textTheme.titleMedium,
                              ),
                              Text('${dataHora(p['dataCriacao'])} · ${moeda(p['valorTotal'])}'),
                              if (textoTempo(p) != null) Text(textoTempo(p)!),
                              if (p['entregador'] != null) Text('Entregador: ${p['entregador']}'),
                              for (final i in p['itens'])
                                Text(
                                  '${quantidade(i['quantidade'])}× ${i['nome']}'
                                  '${detalheItem(i).isEmpty ? '' : ' (${detalheItem(i)})'}',
                                ),
                              if (p['codigoRastreio'] != null) Text('Rastreio: ${p['codigoRastreio']}'),
                              BotaoAcao('Repetir pedido', () async {
                                final faltaram = await estado.repetir(p['itens']);
                                if (!context.mounted) return;
                                if (faltaram.isNotEmpty) avisar(context, 'Escolha no cardápio: ${faltaram.join(', ')}');
                                if (faltaram.length < (p['itens'] as List).length) irParaCarrinho();
                              }),
                            ],
                          ),
                        ),
                      ),
                  ],
                ),
              ),
      ),
    ],
  );
}
