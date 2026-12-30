import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../api.dart';
import '../estado.dart';
import '../util.dart';
import '../widgets.dart';

/// Acompanhamento do pedido feito neste aparelho, com o PIX enquanto não for pago.
class TelaPagamento extends StatefulWidget {
  const TelaPagamento(this.estado, this.token, {super.key});
  final Estado estado;
  final String token;

  @override
  State<TelaPagamento> createState() => _TelaPagamentoState();
}

class _TelaPagamentoState extends State<TelaPagamento> {
  Map<String, dynamic>? _pedido, _pagamento;
  String? _erro;
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    _atualizar();
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  Future<void> _atualizar() async {
    _timer?.cancel();
    final api = widget.estado.api, base = '/carrinhos/${widget.token}';
    try {
      final pedido = await api.get('$base/acompanhamento');
      Map<String, dynamic>? pagamento;
      try {
        pagamento = await api.get('$base/pagamento');
      } on ApiException catch (e) {
        if (e.status != 404) rethrow;
      }
      _pedido = pedido;
      _pagamento = pagamento;
      _erro = null;
    } on ApiException catch (e) {
      _erro = e.mensagem;
    }
    if (!mounted) return;
    setState(() {});
    if (!const ['ENTREGUE', 'CANCELADO', 'DEVOLVIDO'].contains(_pedido?['situacao'])) {
      _timer?.cancel();
      _timer = Timer(Duration(seconds: _pedido?['situacao'] == 'AGUARDANDO_PAGAMENTO' ? 5 : 15), _atualizar);
    }
  }

  @override
  Widget build(BuildContext context) {
    final p = _pedido;
    final aguardando = p?['situacao'] == 'AGUARDANDO_PAGAMENTO';
    final pix = _pagamento?['situacao'] == 'PENDENTE' ? _pagamento!['pix'] : null;
    return Scaffold(
      appBar: AppBar(title: const Text('Seu pedido')),
      body: p == null
          ? (_erro == null
                ? const Center(child: CircularProgressIndicator())
                : Aviso(
                    icone: Icons.wifi_off,
                    texto: _erro!,
                    acao: () {
                      setState(() => _erro = null); // volta o indicador enquanto tenta
                      _atualizar();
                    },
                  ))
          : RefreshIndicator(
              onRefresh: _atualizar,
              child: ListView(
                padding: const EdgeInsets.all(16),
                children: [
                  Text('Pedido ${p['pedidoId']}', style: Theme.of(context).textTheme.titleLarge),
                  Text('${statusPedido(p)} · ${moeda(p['valorTotal'])}'),
                  if (pagaNaEntrega(p) && !const ['ENTREGUE', 'CANCELADO', 'DEVOLVIDO'].contains(p['situacao']))
                    Text(
                      'Pague na entrega: ${p['formaPagamento'] == 'DINHEIRO' ? 'dinheiro' : 'cartão na maquininha'}'
                      '${p['trocoPara'] != null ? ' (troco para ${moeda(p['trocoPara'])})' : ''}',
                    ),
                  if (p['entregadorNome'] != null) Text('Entregador: ${p['entregadorNome']}'),
                  if (p['codigoEntrega'] != null) Text('Código de entrega: ${p['codigoEntrega']}'),
                  if (textoTempo(p) != null) Text(textoTempo(p)!),
                  if (p['codigoRastreio'] != null) Text('Rastreio: ${p['codigoRastreio']}'),
                  if (_erro != null) Text(_erro!, style: TextStyle(color: Theme.of(context).colorScheme.error)),
                  const SizedBox(height: 16),
                  if (aguardando && pix != null) ...[
                    Center(
                      child: ColoredBox(
                        color: Colors.white,
                        child: Imagem(
                          widget.estado.api.url('/carrinhos/${widget.token}/pagamento/qrcode.png'),
                          tamanho: 240,
                        ),
                      ),
                    ),
                    const SizedBox(height: 12),
                    SelectableText('${pix['copiaECola']}', maxLines: 3),
                    FilledButton.icon(
                      icon: const Icon(Icons.copy),
                      label: const Text('Copiar código PIX'),
                      onPressed: () async {
                        await Clipboard.setData(ClipboardData(text: pix['copiaECola']));
                        if (context.mounted) avisar(context, 'Código copiado. Cole no app do seu banco.');
                      },
                    ),
                  ] else if (aguardando)
                    BotaoAcao('Gerar PIX', () async {
                      // cobrança anterior expirada ou recusada: sem chave fixa, para o servidor criar outra
                      await widget.estado.api.post(
                        '/carrinhos/${widget.token}/pagamento',
                        corpo: {'formaPagamento': 'PIX'},
                      );
                      await _atualizar();
                    }),
                ],
              ),
            ),
    );
  }
}
