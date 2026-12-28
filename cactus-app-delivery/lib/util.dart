String moeda(num? valor) {
  final v = (valor ?? 0).toDouble();
  final partes = v.abs().toStringAsFixed(2).split('.');
  final inteiro = partes[0].replaceAllMapped(RegExp(r'\B(?=(\d{3})+(?!\d))'), (_) => '.');
  return '${v < 0 ? '-' : ''}R\$ $inteiro,${partes[1]}';
}

String quantidade(num q) => q == q.roundToDouble() ? q.toInt().toString() : q.toString().replaceAll('.', ',');

String dataHora(String? iso) {
  final d = DateTime.tryParse(iso ?? '')?.toLocal();
  if (d == null) return '';
  String p(int n) => n.toString().padLeft(2, '0');
  return '${p(d.day)}/${p(d.month)}/${d.year} ${p(d.hour)}:${p(d.minute)}';
}

/// A hora vem no fuso da loja e é mostrada como veio.
String textoFechada(String? proxima) {
  final d = DateTime.tryParse(proxima ?? '');
  String p(int n) => n.toString().padLeft(2, '0');
  final quando = d == null ? '' : ' (abre ${p(d.day)}/${p(d.month)} às ${p(d.hour)}:${p(d.minute)})';
  return 'A loja está fechada agora$quando. Você pode montar o carrinho e finalizar quando ela abrir.';
}

String digitos(String s) => s.replaceAll(RegExp(r'\D'), '');

const _situacoes = {
  'AGUARDANDO_PAGAMENTO': 'Aguardando pagamento',
  'PAGO': 'Pagamento confirmado',
  'EM_SEPARACAO': 'Em preparo',
  'ENVIADO': 'Saiu para entrega',
  'ENTREGUE': 'Entregue',
  'CANCELADO': 'Cancelado',
  'DEVOLVIDO': 'Devolvido',
};
String situacao(String? s) => _situacoes[s] ?? s ?? '';

/// Situação com a etapa de preparo do delivery, quando a loja informa.
String statusPedido(Map<String, dynamic> p) => switch ((p['situacao'], p['etapa'])) {
  ('PAGO' || 'EM_SEPARACAO', 'EM_PREPARO') => 'Em preparo',
  ('PAGO' || 'EM_SEPARACAO', 'PRONTO') => p['servicoFrete'] == 'RETIRADA_NA_LOJA' ? 'Pronto para retirada' : 'Pronto',
  ('EM_SEPARACAO', 'SAIU_PARA_ENTREGA') => 'Saiu para entrega',
  ('PAGO', _) when pagaNaEntrega(p) => 'Confirmado',
  _ => situacao(p['situacao']),
};

bool pagaNaEntrega(Map<String, dynamic> p) => const ['DINHEIRO', 'MAQUININHA'].contains(p['formaPagamento']);

/// "Tempo estimado: 40 min" (null sem estimativa ou com o pedido encerrado).
String? textoTempo(Map<String, dynamic> p) =>
    p['tempoEstimadoMin'] == null || const ['ENTREGUE', 'CANCELADO', 'DEVOLVIDO'].contains(p['situacao'])
    ? null
    : 'Tempo estimado: ${p['tempoEstimadoMin']} min';

/// Aceita o link do e-mail de acesso inteiro ou só o código.
String tokenDeAcesso(String colado) {
  final texto = colado.trim();
  return Uri.tryParse(texto)?.queryParameters['token'] ?? texto;
}
