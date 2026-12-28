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

/// Aceita o link do e-mail de acesso inteiro ou só o código.
String tokenDeAcesso(String colado) {
  final texto = colado.trim();
  return Uri.tryParse(texto)?.queryParameters['token'] ?? texto;
}
