import 'package:flutter/material.dart';

import '../push.dart';
import '../util.dart';
import '../widgets.dart';

/// Central de notificações e preferências. [abrirDestino] leva ao conteúdo tocado.
class TelaNotificacoes extends StatelessWidget {
  const TelaNotificacoes(this.push, {super.key, required this.abrirDestino});
  final Push push;
  final void Function(Map<String, dynamic> notificacao) abrirDestino;

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Notificações')),
    body: Column(
      children: [
        const ListTile(
          leading: Icon(Icons.receipt_long),
          title: Text('Pedidos e pagamentos'),
          subtitle: Text('Avisos sobre o andamento das suas compras.'),
        ),
        ListenableBuilder(
          listenable: push,
          builder: (context, _) => SwitchListTile(
            secondary: const Icon(Icons.local_offer),
            title: const Text('Ofertas e novidades'),
            subtitle: const Text('Aceito receber promoções desta loja. Posso desligar quando quiser.'),
            value: push.marketing,
            onChanged: push.aceitarMarketing,
          ),
        ),
        const Divider(height: 1),
        Expanded(
          child: Carregar(
            busca: push.listar,
            vazio: 'Nenhuma notificação por aqui.',
            tela: (lista) => ListView(
              physics: const AlwaysScrollableScrollPhysics(),
              children: [for (final n in lista) _Item(push, n as Map<String, dynamic>, abrirDestino)],
            ),
          ),
        ),
      ],
    ),
  );
}

class _Item extends StatefulWidget {
  const _Item(this.push, this.n, this.abrirDestino);
  final Push push;
  final Map<String, dynamic> n;
  final void Function(Map<String, dynamic>) abrirDestino;

  @override
  State<_Item> createState() => _ItemState();
}

class _ItemState extends State<_Item> {
  late bool _lida = widget.n['lidaEm'] != null;

  @override
  Widget build(BuildContext context) {
    final n = widget.n;
    final imagem = n['imagemUrl'] as String?;
    return ListTile(
      leading: imagem == null
          ? Icon(_lida ? Icons.notifications_none : Icons.notifications_active)
          : Imagem(imagem.startsWith('/') ? '${widget.push.api.base}$imagem' : imagem, tamanho: 48),
      title: Text('${n['titulo']}', style: TextStyle(fontWeight: _lida ? null : FontWeight.bold)),
      subtitle: Text('${n['texto']}\n${dataHora(n['criadaEm'])}'),
      isThreeLine: true,
      onTap: () {
        if (!_lida) widget.push.aberta(n['id']);
        setState(() => _lida = true);
        widget.abrirDestino(n);
      },
    );
  }
}
