import 'package:flutter/material.dart';

import '../api.dart';
import '../estado.dart';
import '../models.dart';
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
  String _forma = 'PIX';
  final _troco = TextEditingController();
  final _indicacao = TextEditingController();
  num _credito = 0;
  bool _usarSaldo = false, _indicacaoAtiva = false;

  @override
  void initState() {
    super.initState();
    _preencher();
    _fidelidade();
    // entrega só por bairro: a retirada já pode ser oferecida sem CEP nem bairro
    if (_porBairro) _calcular().ignore();
  }

  Loja? get _loja => widget.estado.loja;
  bool get _porBairro => _loja?.somenteBairro ?? false;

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

  Future<void> _fidelidade() async {
    final e = widget.estado;
    try {
      final caminho = '${e.api.vitrine}/fidelidade';
      final programa = await e.api.get('$caminho/programa');
      final saldo = e.sessao == null ? null : await e.api.get(caminho, sessao: e.sessao);
      if (!mounted) return;
      setState(() {
        _indicacaoAtiva = programa['indicacaoAtivo'] == true;
        _credito = saldo?['credito'] ?? 0;
      });
    } catch (_) {
      // sem programa de vantagens o checkout segue igual
    }
  }

  @override
  void dispose() {
    for (final c in _c.values) {
      c.dispose();
    }
    _troco.dispose();
    _indicacao.dispose();
    super.dispose();
  }

  String _v(String k) => _c[k]!.text.trim();

  Future<void> _calcular() async {
    final cep = digitos(_v('cep'));
    final bairro = _v('bairro');
    if (cep.length != 8 && !_porBairro && !(_loja?.bairros.any((b) => b.nome == bairro) ?? false)) {
      avisar(context, 'Informe o CEP com 8 números.');
      return;
    }
    final e = widget.estado;
    final q = Uri(
      queryParameters: {
        if (cep.length == 8) 'cep': cep,
        if (bairro.isNotEmpty) 'bairro': bairro,
        if (e.cupom.isNotEmpty) 'cupom': e.cupom,
      },
    ).query;
    final r = await e.api.get('/carrinhos/${e.carrinho!.token}/frete?$q') as List;
    if (!mounted) return;
    setState(() {
      _opcoes = r;
      _frete = r.any((o) => o['servico'] == 'ENTREGA_BAIRRO')
          ? 'ENTREGA_BAIRRO'
          : (r.any((o) => o['servico'] == _frete) ? _frete : null);
    });
    if (r.isEmpty && (cep.length == 8 || bairro.isNotEmpty)) avisar(context, 'Não entregamos neste endereço.');
  }

  Future<void> _calcularAvisando() async {
    try {
      await _calcular();
    } on ApiException catch (e) {
      if (mounted) avisar(context, e.mensagem);
    }
  }

  /// Itens, taxa de entrega e total antes de confirmar; o valor que vale é o calculado pelo servidor.
  Widget _resumo() {
    final c = widget.estado.carrinho;
    if (c == null) return const SizedBox.shrink();
    final taxa = _opcoes.where((o) => o['servico'] == _frete).firstOrNull?['valor'] as num?;
    Widget linha(String rotulo, String valor, [TextStyle? estilo]) => Row(
      children: [
        Expanded(child: Text(rotulo, style: estilo)),
        Text(valor, style: estilo),
      ],
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const _Secao('Resumo'),
        linha('Itens', moeda(c.total)),
        if (c.descontoCombos > 0) linha('Combos', '-${moeda(c.descontoCombos)}'),
        linha('Entrega', taxa == null ? 'a calcular' : (taxa == 0 ? 'Grátis' : moeda(taxa))),
        linha('Total', moeda(c.total - c.descontoCombos + (taxa ?? 0)), Theme.of(context).textTheme.titleMedium),
        if (widget.estado.cupom.isNotEmpty || _usarSaldo) const Text('Cupom e crédito entram no total do pedido.'),
        const SizedBox(height: 12),
      ],
    );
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
      'cepEntrega': digitos(_v('cep')).isEmpty ? null : digitos(_v('cep')),
      'logradouroEntrega': end('logradouro'),
      'numeroEntrega': end('numero'),
      'complementoEntrega': end('complemento'),
      'bairroEntrega': end('bairro'),
      'municipioEntrega': end('municipio'),
      'ufEntrega': end('uf')?.toUpperCase(),
      'servicoFrete': _frete,
      'formaPagamento': _forma,
      if (_usarSaldo) 'usarSaldo': true,
      if (_indicacao.text.trim().isNotEmpty) 'codigoIndicacao': _indicacao.text.trim(),
      if (_forma == 'DINHEIRO') 'trocoPara': num.tryParse(_troco.text.trim().replaceAll(',', '.')),
    });
    if (!mounted) return;
    Navigator.of(context).pushReplacement(MaterialPageRoute(builder: (_) => TelaPagamento(widget.estado, token)));
  }

  String _minutos(String servico) {
    final t = _loja?.tempo(servico, _v('bairro'));
    return t == null ? '' : ' · cerca de $t min';
  }

  Widget _campo(
    String k,
    String rotulo, {
    int max = 150,
    TextInputType? teclado,
    bool obrigatorio = false,
    String? Function(String)? valida,
    ValueChanged<String>? aoMudar,
  }) => TextFormField(
    controller: _c[k],
    onChanged: aoMudar,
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
              const _Secao('Seus dados'),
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
              const _Secao('Entrega'),
              if (_loja?.bairros.isNotEmpty ?? false)
                DropdownButtonFormField<String>(
                  isExpanded: true,
                  decoration: InputDecoration(labelText: _porBairro ? 'Bairro (para entrega)' : 'Bairro com taxa fixa'),
                  items: [
                    for (final b in _loja!.bairros)
                      DropdownMenuItem(
                        value: b.nome,
                        child: Text('${b.nome} · ${b.taxa == 0 ? 'grátis' : moeda(b.taxa)}'),
                      ),
                  ],
                  onChanged: (b) {
                    _c['bairro']!.text = b ?? '';
                    _calcularAvisando();
                  },
                ),
              _campo(
                'cep',
                _porBairro ? 'CEP (opcional)' : 'CEP',
                max: 9,
                teclado: TextInputType.number,
                obrigatorio: !_porBairro && _frete != _retirada,
                aoMudar: (t) {
                  if (digitos(t).length == 8) _calcularAvisando();
                },
              ),
              const SizedBox(height: 8),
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
                          '${o['prazoDias'] > 0 ? ' · ${o['prazoDias']} dia(s)' : ''}'
                          '${_minutos(o['servico'])}',
                        ),
                      ),
                  ],
                ),
              ),
              if (entrega) ...[
                _campo('logradouro', 'Rua', obrigatorio: true),
                _campo('numero', 'Número', max: 20, obrigatorio: true),
                _campo('complemento', 'Complemento', max: 60),
                // o bairro com taxa já foi escolhido na lista acima
                if (_frete != 'ENTREGA_BAIRRO') _campo('bairro', 'Bairro', max: 80),
                _campo('municipio', 'Cidade', max: 80, obrigatorio: true),
                _campo('uf', 'UF', max: 2, obrigatorio: true, valida: (v) => v.length == 2 ? null : '2 letras'),
              ],
              const _Secao('Pagamento'),
              if (_loja?.pagamentoNaEntrega ?? false) ...[
                RadioGroup<String>(
                  groupValue: _forma,
                  onChanged: (f) => setState(() => _forma = f!),
                  child: const Column(
                    children: [
                      RadioListTile(value: 'PIX', title: Text('PIX agora')),
                      RadioListTile(value: 'DINHEIRO', title: Text('Dinheiro na entrega')),
                      RadioListTile(value: 'MAQUININHA', title: Text('Cartão na entrega (maquininha)')),
                    ],
                  ),
                ),
                if (_forma == 'DINHEIRO')
                  TextFormField(
                    controller: _troco,
                    keyboardType: const TextInputType.numberWithOptions(decimal: true),
                    decoration: const InputDecoration(labelText: 'Troco para quanto? (opcional)'),
                  ),
              ] else
                const ListTile(leading: Icon(Icons.pix), title: Text('Pagamento por PIX')),
              if (_credito > 0)
                SwitchListTile(
                  value: _usarSaldo,
                  onChanged: (v) => setState(() => _usarSaldo = v),
                  title: Text('Usar meu crédito (${moeda(_credito)})'),
                  subtitle: const Text('O desconto aparece no total do pedido.'),
                ),
              if (_indicacaoAtiva)
                TextFormField(
                  controller: _indicacao,
                  maxLength: 12,
                  textCapitalization: TextCapitalization.characters,
                  decoration: const InputDecoration(
                    labelText: 'Código de indicação (primeira compra)',
                    counterText: '',
                  ),
                ),
              _resumo(),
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

class _Secao extends StatelessWidget {
  const _Secao(this.titulo);
  final String titulo;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.only(top: 16, bottom: 4),
    child: Text(titulo, style: Theme.of(context).textTheme.titleMedium),
  );
}
