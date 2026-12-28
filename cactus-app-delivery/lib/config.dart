/// Definidos no build: `--dart-define=API_URL=... --dart-define=LOJA_SUBDOMINIO=...`.
class Config {
  /// 10.0.2.2 é o computador visto de dentro do emulador Android.
  static const apiUrl = String.fromEnvironment('API_URL', defaultValue: 'http://10.0.2.2:8092');
  static const subdominio = String.fromEnvironment('LOJA_SUBDOMINIO', defaultValue: 'demo');
  static const pushSimulado = bool.fromEnvironment('PUSH_SIMULADO');
}
