import 'dart:convert';

import 'package:cactus_delivery/api.dart';
import 'package:cactus_delivery/estado.dart';
import 'package:cactus_delivery/main.dart';
import 'package:cactus_delivery/util.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

class CofreMemoria implements Cofre {
  final dados = <String, String?>{};
  @override
  Future<String?> ler(String chave) async => dados[chave];
  @override
  Future<void> gravar(String chave, String? valor) async => dados[chave] = valor;
}

http.Response json(Object corpo, [int status = 200]) => http.Response.bytes(utf8.encode(jsonEncode(corpo)), status);

void main() {
  test('formatos e token de acesso', () {
    expect(moeda(1234.5), r'R$ 1.234,50');
    expect(tokenDeAcesso(' https://x.com/entrar?token=abc '), 'abc');
    expect(tokenDeAcesso('abc'), 'abc');
  });

  test('erro da API usa o detail do 4xx e esconde o do 5xx', () async {
    Api api(int status) => Api(cliente: MockClient((_) async => json({'detail': 'Cupom inválido'}, status)));
    await expectLater(api(422).get('/x'), throwsA(predicate((e) => '$e' == 'Cupom inválido')));
    await expectLater(api(500).get('/x'), throwsA(predicate((e) => '$e' != 'Cupom inválido')));
  });

  test('finalizar envia PIX e cupom, guarda o pedido e solta o carrinho', () async {
    final chamadas = <http.Request>[];
    final cofre = CofreMemoria()..dados['carrinho'] = 't1';
    final estado = Estado(
      Api(
        cliente: MockClient((r) async {
          chamadas.add(r);
          return r.method == 'GET' ? json({'token': 't1', 'situacao': 'ABERTO', 'itens': []}) : json({});
        }),
      ),
      cofre,
    )..cupom = 'DEZ';
    await estado.atualizarCarrinho();
    await estado.finalizar({'nome': 'Ana'});
    final corpo = jsonDecode(chamadas[1].body);
    expect([corpo['formaPagamento'], corpo['cupom']], ['PIX', 'DEZ']);
    expect(chamadas[2].headers['Idempotency-Key'], 'inicio-t1-PIX');
    expect([cofre.dados['pedido'], cofre.dados['carrinho']], ['t1', null]);
  });

  testWidgets('sem conexão mostra aviso e tentar de novo', (tester) async {
    final api = Api(cliente: MockClient((_) async => throw http.ClientException('sem rede')));
    await tester.pumpWidget(App(Estado(api, CofreMemoria())));
    await tester.pumpAndSettle();
    expect(find.text('Tentar de novo'), findsOneWidget);
  });
}
