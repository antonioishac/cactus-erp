import 'dart:math';

import 'package:flutter/foundation.dart';

import 'api.dart';
import 'config.dart';
import 'estado.dart';

/// Fonte do token de push. O adaptador do Firebase (PUSH-5) implementa esta interface;
/// é em [token] que ele pede a permissão do sistema.
abstract class ProvedorPush {
  /// `null` = push indisponível neste aparelho.
  Future<String?> token(Cofre cofre);

  /// Carga (`data`) dos pushes tocados pelo usuário, inclusive o que abriu o app.
  Stream<Map<String, dynamic>> get aberturas;
}

/// Padrão: sem Firebase e sem google-services.
class SemPush implements ProvedorPush {
  const SemPush();
  @override
  Future<String?> token(Cofre cofre) async => null;
  @override
  Stream<Map<String, dynamic>> get aberturas => const Stream.empty();
}

/// Token local para testar contra o `SIMULADOR` do backend (`--dart-define=PUSH_SIMULADO=true`).
class PushSimulado extends SemPush {
  const PushSimulado();
  @override
  Future<String?> token(Cofre cofre) async {
    var t = await cofre.ler('pushSimulado');
    if (t == null) {
      final r = Random.secure();
      t = 'sim-${List.generate(24, (_) => r.nextInt(16).toRadixString(16)).join()}';
      await cofre.gravar('pushSimulado', t);
    }
    return t;
  }
}

ProvedorPush provedorPadrao() => Config.pushSimulado ? const PushSimulado() : const SemPush();

/// Registro do aparelho, consentimento e central. Nada aqui derruba o app:
/// sem backend (404) ou sem rede, tudo segue e é sincronizado no próximo registro.
class Push extends ChangeNotifier {
  Push(this.api, this.cofre, this.provedor);
  final Api api;
  final Cofre cofre;
  final ProvedorPush provedor;

  String? _token;
  int? _dispositivo;

  /// Consentimento de marketing (LGPD): só vale se o cliente ligar. A escolha local prevalece.
  bool marketing = false;
  int naoLidas = 0;

  bool get registrado => _dispositivo != null;
  String get _base => '${api.vitrine}/push';

  Future<void> registrar(String? sessao) async {
    try {
      marketing = await cofre.ler('marketing') != null;
      notifyListeners();
      final token = await provedor.token(cofre);
      if (token == null) return;
      final r = await api.post(
        '$_base/dispositivos',
        sessao: sessao,
        corpo: {
          'token': token,
          'plataforma': defaultTargetPlatform == TargetPlatform.iOS ? 'IOS' : 'ANDROID',
          'aceitaMarketing': marketing,
        },
      );
      _token = token;
      _dispositivo = r['dispositivoId'] as int;
      if (r['aceitaMarketing'] != marketing) await _enviarPreferencia();
      final pedido = await cofre.ler('pedido');
      if (pedido != null) await acompanhar(pedido);
      await listar();
    } catch (e) {
      debugPrint('push: registro adiado ($e)');
    }
    notifyListeners();
  }

  /// Status do pedido sem login: o token do carrinho prova que ele é deste aparelho.
  Future<void> acompanhar(String carrinhoToken) async {
    if (_dispositivo == null) return;
    try {
      await api.post('$_base/dispositivos/$_dispositivo/pedidos', corpo: {'token': _token, 'carrinhoToken': carrinhoToken});
    } on ApiException catch (e) {
      debugPrint('push: acompanhamento adiado ($e)');
    }
  }

  Future<void> aceitarMarketing(bool aceita) async {
    marketing = aceita;
    notifyListeners();
    // guarda a data do consentimento
    await cofre.gravar('marketing', aceita ? DateTime.now().toUtc().toIso8601String() : null);
    try {
      await _enviarPreferencia();
    } on ApiException catch (e) {
      debugPrint('push: preferência adiada ($e)');
    }
  }

  Future<void> _enviarPreferencia() async {
    if (_dispositivo == null) return;
    await api.put('$_base/dispositivos/$_dispositivo/preferencias', {'token': _token, 'aceitaMarketing': marketing});
  }

  /// Sair ou excluir a conta: desliga o vínculo do aparelho e zera o consentimento.
  Future<void> desligar() async {
    try {
      if (_dispositivo != null) await api.delete('$_base/dispositivos/$_dispositivo', corpo: {'token': _token});
    } on ApiException catch (e) {
      debugPrint('push: desligamento falhou ($e)');
    }
    _dispositivo = null;
    naoLidas = 0;
    marketing = false;
    await cofre.gravar('marketing', null);
    notifyListeners();
  }

  Future<List<dynamic>> listar() async {
    if (_dispositivo == null) return [];
    final q = Uri(queryParameters: {'dispositivoId': '$_dispositivo', 'token': _token!}).query;
    List<dynamic> lista;
    try {
      lista = await api.get('$_base/notificacoes?$q') ?? [];
    } on ApiException catch (e) {
      if (e.status != 404) rethrow;
      lista = [];
    }
    naoLidas = lista.where((n) => n['lidaEm'] == null).length;
    notifyListeners();
    return lista;
  }

  Future<void> aberta(Object? notificacaoId) async {
    final id = int.tryParse('$notificacaoId');
    if (_dispositivo == null || id == null) return;
    try {
      await api.post('$_base/notificacoes/$id/aberta', corpo: {'dispositivoId': _dispositivo, 'token': _token});
      await listar();
    } on ApiException catch (e) {
      debugPrint('push: abertura não registrada ($e)');
    }
  }
}
