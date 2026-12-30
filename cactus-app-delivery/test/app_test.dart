import 'dart:convert';

import 'package:cactus_delivery/api.dart';
import 'package:cactus_delivery/estado.dart';
import 'package:cactus_delivery/main.dart';
import 'package:cactus_delivery/models.dart';
import 'package:cactus_delivery/push.dart';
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
  test('formatos', () {
    expect(moeda(1234.5), r'R$ 1.234,50');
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

  test('finalizar sem confirmação: carrinho já finalizado no servidor vale como pedido feito', () async {
    var finalizado = false;
    final cofre = CofreMemoria()..dados['carrinho'] = 't1';
    final estado = Estado(
      Api(
        cliente: MockClient((r) async {
          if (r.url.path.endsWith('/finalizar-compra')) {
            finalizado = true;
            return json({'detail': 'Este carrinho já foi finalizado'}, 409);
          }
          return json({'token': 't1', 'situacao': finalizado ? 'FINALIZADO' : 'ABERTO', 'itens': []});
        }),
      ),
      cofre,
    );
    await estado.atualizarCarrinho();
    await estado.finalizar({'nome': 'Ana', 'formaPagamento': 'DINHEIRO'});
    expect([cofre.dados['pedido'], estado.carrinho], ['t1', null]);
  });

  test('na entrega não gera cobrança e mostra o pedido como confirmado', () async {
    final chamadas = <http.Request>[];
    final estado = Estado(
      Api(
        cliente: MockClient((r) async {
          chamadas.add(r);
          return r.method == 'GET' ? json({'token': 't1', 'situacao': 'ABERTO', 'itens': []}) : json({});
        }),
      ),
      CofreMemoria()..dados['carrinho'] = 't1',
    );
    await estado.atualizarCarrinho();
    await estado.finalizar({'nome': 'Ana', 'formaPagamento': 'DINHEIRO'});
    expect(chamadas.length, 2);
    expect(jsonDecode(chamadas[1].body)['formaPagamento'], 'DINHEIRO');
    expect(statusPedido({'situacao': 'PAGO', 'formaPagamento': 'DINHEIRO'}), 'Confirmado');
  });

  test('excluir conta apaga os tokens guardados no aparelho', () async {
    final cofre = CofreMemoria()..dados.addAll({'sessao': 's', 'pedido': 'p', 'carrinho': 'c'});
    final estado = Estado(Api(cliente: MockClient((_) async => json({}))), cofre)
      ..sessao = 's'
      ..tokenPedido = 'p';
    await estado.excluirConta();
    expect([estado.sessao, estado.tokenPedido, cofre.dados['sessao'], cofre.dados['pedido'], cofre.dados['carrinho']],
        everyElement(isNull));
  });

  test('preço das opções: MAIOR cobra a mais cara, SOMA soma; texto do item', () {
    GrupoOpcao grupo(String regra) => GrupoOpcao.de({
      'regraPreco': regra,
      'opcoes': [
        {'id': 1, 'preco': 5},
        {'id': 2, 'preco': 8},
        {'id': 3, 'preco': 9, 'ativa': false},
      ],
    });
    expect(grupo('MAIOR').acrescimo({1, 2, 3}), 8);
    expect(grupo('SOMA').acrescimo({1, 2}), 13);
    expect(
      detalheItem({
        'opcoes': [
          {'grupo': 'Borda', 'nome': 'Catupiry'},
        ],
        'observacao': 'sem cebola',
      }),
      'Borda: Catupiry · sem cebola',
    );
  });

  test('push: marketing desligado por padrão, escolha sincronizada e 404 ignorado', () async {
    final chamadas = <http.Request>[];
    var status = 404;
    final cofre = CofreMemoria();
    final api = Api(
      cliente: MockClient((r) async {
        chamadas.add(r);
        if (status == 404) return json({}, 404);
        if (r.method == 'GET') {
          return json([
            {'id': 1, 'lidaEm': null},
          ]);
        }
        return json({'dispositivoId': 7, 'aceitaMarketing': false});
      }),
    );
    final push = Push(api, cofre, const PushSimulado());
    await push.registrar(null);
    await push.aceitarMarketing(true);
    expect([push.registrado, push.marketing, chamadas.length], [false, true, 1]);
    expect(jsonDecode(chamadas.single.body)['aceitaMarketing'], false);

    status = 200;
    await push.registrar('s1');
    expect(chamadas[1].headers['X-Sessao-Cliente'], 's1');
    expect([chamadas[2].method, jsonDecode(chamadas[2].body)['aceitaMarketing']], ['PUT', true]);
    expect(push.naoLidas, 1);

    await push.desligar();
    expect([chamadas.last.method, push.marketing, cofre.dados['marketing']], ['DELETE', false, null]);
  });

  test('push: aparelho sem login acompanha o último pedido', () async {
    final chamadas = <http.Request>[];
    final push = Push(
      Api(cliente: MockClient((r) async {
        chamadas.add(r);
        return r.method == 'GET' ? json([]) : json({'dispositivoId': 7, 'aceitaMarketing': false});
      })),
      CofreMemoria()..dados['pedido'] = 'c1',
      const PushSimulado(),
    );
    await push.registrar(null);
    final seguir = chamadas.singleWhere((r) => r.url.path.endsWith('/dispositivos/7/pedidos'));
    expect(jsonDecode(seguir.body)['carrinhoToken'], 'c1');
  });

  test('push: sem provedor não chama o servidor', () async {
    final api = Api(cliente: MockClient((_) async => fail('não deveria chamar')));
    final push = Push(api, CofreMemoria(), const SemPush());
    await push.registrar(null);
    await push.aceitarMarketing(true);
    expect(await push.listar(), isEmpty);
  });

  test('entrega: pedido mínimo, tempo por bairro e etapa do pedido', () {
    final loja = Loja.de({
      'id': 1,
      'entrega': {
        'pedidoMinimo': 30,
        'somenteBairro': true,
        'bairros': [
          {'bairro': 'Centro', 'taxa': 5, 'tempoMinutos': 25},
        ],
      },
    });
    expect([loja.falta(20), loja.falta(30), loja.tempo('ENTREGA_BAIRRO', 'Centro')], [10, 0, 25]);
    expect(
      statusPedido({'situacao': 'EM_SEPARACAO', 'etapa': 'PRONTO', 'servicoFrete': 'RETIRADA_NA_LOJA'}),
      'Pronto para retirada',
    );
    expect(statusPedido({'situacao': 'ENTREGUE', 'etapa': 'SAIU_PARA_ENTREGA'}), 'Entregue');
  });

  test('favoritos ficam no aparelho e somem ao excluir a conta', () async {
    final cofre = CofreMemoria()..dados['favoritos'] = '3';
    final estado = Estado(Api(cliente: MockClient((_) async => json({'id': 1}))), cofre);
    await estado.iniciar();
    await estado.alternarFavorito(7);
    expect(cofre.dados['favoritos'], '3,7');
    await estado.alternarFavorito(3);
    expect(estado.favoritos, {7});
    await estado.excluirConta();
    expect([estado.favoritos, cofre.dados['favoritos']], [<int>{}, null]);
  });

  testWidgets('sem conexão mostra aviso e tentar de novo', (tester) async {
    final api = Api(cliente: MockClient((_) async => throw http.ClientException('sem rede')));
    await tester.pumpWidget(App(Estado(api, CofreMemoria())));
    await tester.pumpAndSettle();
    expect(find.text('Tentar de novo'), findsOneWidget);
  });
}
