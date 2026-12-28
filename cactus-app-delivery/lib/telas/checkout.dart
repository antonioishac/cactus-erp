import 'package:flutter/material.dart';

import '../api.dart';
import '../estado.dart';
import '../util.dart';
import '../widgets.dart';
import 'pagamento.dart';

const _retirada = 'RETIRADA_NA_LOJA';

/// Identificação, entrega (frete por CEP ou retirada) e confirmação em PIX.
class TelaCheckout extends StatefulWidget {
  const TelaCheckout(this.estado, {super.key});
  final Estado estado;

  @override
  State<TelaCheckout> createState() => _TelaCheckoutState();
}

class _TelaCheckoutState extends State<TelaCheckout> {
  final _form = GlobalKey<FormState>();
  final _c = {
    for (final k in [
      'nome', 'email', 'cpf', 'telefone', 'cep', 'logradouro', 'numero', 'complemento', 'bairro', 'municipio', 'uf', //
    ])
      k: TextEditingController(),
  };
  List<dynamic> _opcoes = [];
  String? _frete;

  @override
  void initState() {
    super.initState();
    _preencher();
  }

  /// Cliente identificado não digita o cadastro de novo.
  Future<void> _preencher() async {
    final e = widget.estado;
    if (e.sessao == null) return;
    try {
      final cadastro = (await e.api.get('${e.api.vitrine}/meus-dados', sessao: e.sessao))['cadastro'];
      if (!mounted) return;
      for (final k in ['nome', 'email', 'cpf', 'telefone']) {
        if (_c[k]!.text.isEmpty) _c[k]!.text = cadastro[k] ?? '';
      }
    } on ApiException {
      // preenchimento é só conveniência
    }
  }

  @override
  void dispose() {
    for (final c in _c.values) {
      c.dispose();
    }
    super.dispose();
  }

  String _v(String k) => _c[k]!.text.trim();

  Future<void> _calcular() async {
    final cep = digitos(_v('cep'));
    if (cep.length != 8) {
      avisar(context, 'Informe o CEP com 8 números.');
      return;
    }
    final e = widget.estado;
    final q = Uri(queryParameters: {'cep': cep, if (e.cupom.isNotEmpty) 'cupom': e.cupom}).query;
    final r = await e.api.get('/carrinhos/${e.carrinho!.token}/frete?$q') as List;
    if (!mounted) return;
    setState(() {
      _opcoes = r;
      _frete = null;
    });
    if (r.isEmpty) avisar(context, 'Não entregamos neste CEP.');
  }

  Future<void> _confirmar() async {
    if (!_form.currentState!.validate()) {
      avisar(context, 'Confira os campos destacados.');
      return;
    }
    if (_frete == null) {
      avisar(context, 'Calcule e escolha a forma de entrega.');
      return;
    }
    final entrega = _frete != _retirada;
    String? opc(String k) => _v(k).isEmpty ? null : _v(k);
    String? end(String k) => entrega ? opc(k) : null;
    await widget.estado.atualizarLoja();
    if (widget.estado.fechada) return;
    final token = await widget.estado.finalizar({
      'nome': _v('nome'),
      'email': _v('email'),
      'cpf': opc('cpf') == null ? null : digitos(_v('cpf')),
      'telefone': opc('telefone'),
      'cepEntrega': digitos(_v('cep')),
      'logradouroEntrega': end('logradouro'),
      'numeroEntrega': end('numero'),
      'complementoEntrega': end('complemento'),
      'bairroEntrega': end('bairro'),
      'municipioEntrega': end('municipio'),
      'ufEntrega': end('uf')?.toUpperCase(),
      'servicoFrete': _frete,
    });
    if (!mounted) return;
    Navigator.of(context).pushReplacement(MaterialPageRoute(builder: (_) => TelaPagamento(widget.estado, token)));
  }

  Widget _campo(
    String k,
    String rotulo, {
    int max = 150,
    TextInputType? teclado,
    bool obrigatorio = false,
    String? Function(String)? valida,
  }) => TextFormField(
    controller: _c[k],
    keyboardType: teclado,
    maxLength: max,
    decoration: InputDecoration(labelText: rotulo, counterText: ''),
    validator: (t) {
      final v = (t ?? '').trim();
      if (obrigatorio && v.isEmpty) return 'Preencha este campo';
      return valida?.call(v);
    },
  );

  @override
  Widget build(BuildContext context) {
    final entrega = _frete != null && _frete != _retirada;
    return Scaffold(
      appBar: AppBar(title: const Text('Finalizar pedido')),
      body: Form(
        key: _form,
        // SingleChildScrollView (e não ListView) para a validação alcançar campos fora da tela.
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              _campo('nome', 'Nome', max: 120, obrigatorio: true),
              _campo(
                'email',
                'E-mail',
                max: 120,
                teclado: TextInputType.emailAddress,
                obrigatorio: true,
                valida: (v) => v.contains('@') ? null : 'E-mail inválido',
              ),
              _campo('telefone', 'Telefone', max: 20, teclado: TextInputType.phone),
              _campo(
                'cpf',
                'CPF (opcional)',
                max: 14,
                teclado: TextInputType.number,
                valida: (v) => v.isEmpty || digitos(v).length == 11 ? null : 'CPF tem 11 números',
              ),
              _campo('cep', 'CEP', max: 9, teclado: TextInputType.number, obrigatorio: true),
              BotaoAcao('Calcular entrega', _calcular),
              RadioGroup<String>(
                groupValue: _frete,
                onChanged: (s) => setState(() => _frete = s),
                child: Column(
                  children: [
                    for (final o in _opcoes)
                      RadioListTile<String>(
                        value: o['servico'],
                        title: Text(o['nome']),
                        subtitle: Text(
                          '${o['valor'] == 0 ? 'Grátis' : moeda(o['valor'])}'
                          '${o['prazoDias'] > 0 ? ' · ${o['prazoDias']} dia(s)' : ''}',
                        ),
                      ),
                  ],
                ),
              ),
              if (entrega) ...[
                _campo('logradouro', 'Rua', obrigatorio: true),
                _campo('numero', 'Número', max: 20, obrigatorio: true),
                _campo('complemento', 'Complemento', max: 60),
                _campo('bairro', 'Bairro', max: 80),
                _campo('municipio', 'Cidade', max: 80, obrigatorio: true),
                _campo('uf', 'UF', max: 2, obrigatorio: true, valida: (v) => v.length == 2 ? null : '2 letras'),
              ],
              const ListTile(leading: Icon(Icons.pix), title: Text('Pagamento por PIX')),
              FaixaFechada(widget.estado),
              ListenableBuilder(
                listenable: widget.estado,
                builder: (_, _) => BotaoAcao('Confirmar pedido', widget.estado.fechada ? null : _confirmar),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
