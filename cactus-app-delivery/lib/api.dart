import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;

import 'config.dart';

class ApiException implements Exception {
  ApiException(this.mensagem, {this.status = 0});
  final String mensagem;

  /// 0 = sem conexão.
  final int status;
  bool get offline => status == 0;

  @override
  String toString() => mensagem;
}

class Api {
  Api({http.Client? cliente, this.base = Config.apiUrl, this.subdominio = Config.subdominio})
    : _http = cliente ?? http.Client();

  final http.Client _http;
  final String base;
  final String subdominio;

  String get vitrine => '/vitrine/$subdominio';
  String url(String caminho) => '$base/api/v1$caminho';

  Future<dynamic> get(String caminho, {String? sessao}) => _chamar('GET', caminho, sessao: sessao);
  Future<dynamic> post(String caminho, {Object? corpo, String? sessao, String? idempotencia}) =>
      _chamar('POST', caminho, corpo: corpo, sessao: sessao, idempotencia: idempotencia);
  Future<dynamic> put(String caminho, Object corpo) => _chamar('PUT', caminho, corpo: corpo);
  Future<dynamic> delete(String caminho, {Object? corpo, String? sessao}) =>
      _chamar('DELETE', caminho, corpo: corpo, sessao: sessao);

  Future<dynamic> _chamar(String metodo, String caminho, {Object? corpo, String? sessao, String? idempotencia}) async {
    final req = http.Request(metodo, Uri.parse(url(caminho)));
    if (sessao != null) req.headers['X-Sessao-Cliente'] = sessao;
    if (idempotencia != null) req.headers['Idempotency-Key'] = idempotencia;
    if (corpo != null) {
      req.headers['Content-Type'] = 'application/json';
      req.body = jsonEncode(corpo);
    }
    final http.Response res;
    try {
      res = await http.Response.fromStream(
        await _http.send(req).timeout(const Duration(seconds: 20)),
      ).timeout(const Duration(seconds: 20));
    } on TimeoutException {
      throw ApiException('A loja demorou para responder. Tente de novo.');
    } catch (_) {
      throw ApiException('Sem conexão. Verifique sua internet e tente de novo.');
    }
    dynamic json;
    try {
      final texto = utf8.decode(res.bodyBytes, allowMalformed: true);
      json = texto.isEmpty ? null : jsonDecode(texto);
    } on FormatException {
      json = null;
    }
    if (res.statusCode >= 300) {
      // 5xx não repassa detalhe interno para o comprador.
      final detalhe = res.statusCode < 500 && json is Map ? json['detail'] : null;
      throw ApiException(
        detalhe is String ? detalhe : 'Não foi possível concluir. Tente de novo.',
        status: res.statusCode,
      );
    }
    return json;
  }
}
