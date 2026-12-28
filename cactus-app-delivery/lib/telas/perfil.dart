import 'package:flutter/material.dart';

import '../api.dart';
import '../estado.dart';
import '../widgets.dart';
import 'vantagens.dart';

/// Acesso sem senha: o e-mail recebe um código de 6 dígitos.
class Identificacao extends StatefulWidget {
  const Identificacao(this.estado, {super.key});
  final Estado estado;

  @override
  State<Identificacao> createState() => _IdentificacaoState();
}

class _IdentificacaoState extends State<Identificacao> {
  final _email = TextEditingController(), _codigo = TextEditingController();
  bool _enviado = false;

  @override
  void dispose() {
    _email.dispose();
    _codigo.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final e = widget.estado;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        const Text('Entre com o e-mail usado nos pedidos.'),
        TextField(
          controller: _email,
          keyboardType: TextInputType.emailAddress,
          decoration: const InputDecoration(labelText: 'E-mail'),
        ),
        const SizedBox(height: 8),
        BotaoAcao(_enviado ? 'Enviar de novo' : 'Receber acesso por e-mail', () async {
          await e.api.post('${e.api.vitrine}/acesso', corpo: {'email': _email.text.trim()});
          if (mounted) setState(() => _enviado = true);
        }),
        if (_enviado) ...[
          const SizedBox(height: 16),
          const Text('Se houver pedidos com esse e-mail, enviamos um código de 6 dígitos. Ele vale por 10 minutos.'),
          TextField(
            controller: _codigo,
            keyboardType: TextInputType.number,
            maxLength: 6,
            autofillHints: const [AutofillHints.oneTimeCode],
            decoration: const InputDecoration(labelText: 'Código'),
          ),
          const SizedBox(height: 8),
          BotaoAcao('Entrar', () => e.entrar(_email.text.trim(), _codigo.text.trim())),
        ],
      ],
    );
  }
}

class TelaPerfil extends StatelessWidget {
  const TelaPerfil(this.estado, {super.key});
  final Estado estado;

  Future<void> _excluir(BuildContext context) async {
    final sim = await showDialog<bool>(
      context: context,
      builder: (d) => AlertDialog(
        title: const Text('Excluir conta?'),
        content: const Text('Nome, e-mail, telefone, CPF, avaliações e acessos serão apagados. Os pedidos concluídos ficam '
          'guardados sem identificação, porque a lei fiscal exige. Não há como desfazer.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(d, false), child: const Text('Cancelar')),
          FilledButton(onPressed: () => Navigator.pop(d, true), child: const Text('Excluir')),
        ],
      ),
    );
    if (sim != true) return;
    try {
      await estado.excluirConta();
    } on ApiException catch (e) {
      if (context.mounted) avisar(context, e.mensagem);
    }
  }

  @override
  Widget build(BuildContext context) {
    if (estado.sessao == null) return Identificacao(estado);
    return Carregar(
      busca: () async => await estado.conta('meus-dados') as Map,
      tela: (d) => ListView(
        physics: const AlwaysScrollableScrollPhysics(),
        padding: const EdgeInsets.all(16),
        children: [
          for (final (rotulo, chave) in [
            ('Nome', 'nome'),
            ('E-mail', 'email'),
            ('Telefone', 'telefone'),
            ('CPF', 'cpf'),
          ])
            ListTile(title: Text(rotulo), subtitle: Text(d['cadastro']?[chave] ?? '—')),
          ListTile(
            leading: const Icon(Icons.card_giftcard),
            title: const Text('Minhas vantagens'),
            onTap: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => TelaVantagens(estado))),
          ),
          BotaoAcao('Sair', estado.sair),
          TextButton(onPressed: () => _excluir(context), child: const Text('Excluir minha conta')),
        ],
      ),
    );
  }
}
