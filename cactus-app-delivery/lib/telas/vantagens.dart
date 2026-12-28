import 'package:flutter/material.dart';

import '../estado.dart';
import '../util.dart';
import '../widgets.dart';

/// Pontos, selos, crédito e indicação do cliente logado; os valores vêm prontos do servidor.
class TelaVantagens extends StatefulWidget {
  const TelaVantagens(this.estado, {super.key});
  final Estado estado;

  @override
  State<TelaVantagens> createState() => _TelaVantagensState();
}

class _TelaVantagensState extends State<TelaVantagens> {
  int _versao = 0;

  Future<void> _resgatar(int pontos) async {
    final e = widget.estado;
    await e.api.post('${e.api.vitrine}/fidelidade/resgatar-pontos', corpo: {'pontos': pontos}, sessao: e.sessao);
    if (mounted) setState(() => _versao++);
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Minhas vantagens')),
    body: Carregar(
      key: ValueKey(_versao),
      busca: () async => await widget.estado.conta('fidelidade') as Map,
      tela: (s) {
        final p = s['programa'] as Map;
        final codigo = s['codigoIndicacao'] as String?;
        final pontos = (s['pontos'] as num).toInt();
        return ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          padding: const EdgeInsets.all(16),
          children: [
            ListTile(title: const Text('Crédito para usar'), trailing: Text(moeda(s['credito']))),
            if (p['pontosAtivo'] == true) ...[
              ListTile(title: const Text('Pontos'), trailing: Text('$pontos')),
              if (pontos >= (p['resgateMinimo'] as num))
                BotaoAcao('Trocar $pontos pontos por crédito', () => _resgatar(pontos)),
            ],
            if (p['selosAtivo'] == true)
              ListTile(
                title: const Text('Cartão de selos'),
                subtitle: Text('Prêmio: ${moeda(p['seloPremio'])}'),
                trailing: Text('${s['selos']} de ${p['selosNecessarios']}'),
              ),
            if (p['cashbackAtivo'] == true) ListTile(title: Text('Cashback de ${p['cashbackPercentual']}% em cada pedido')),
            if (codigo != null)
              ListTile(
                title: const Text('Indique um amigo'),
                subtitle: Text(
                  'Seu código, para a primeira compra dele. Você ganha ${moeda(p['indicacaoBonusIndicador'])} '
                  'e ele ${moeda(p['indicacaoBonusIndicado'])}.',
                ),
                trailing: SelectableText(codigo),
              ),
            const Divider(),
            for (final l in s['extrato'] as List)
              ListTile(
                dense: true,
                title: Text(l['descricao']),
                trailing: Text(
                  l['carteira'] == 'CREDITO'
                      ? moeda(l['valor'])
                      : '${(l['valor'] as num).toInt()} ${'${l['carteira']}'.toLowerCase()}',
                ),
              ),
          ],
        );
      },
    ),
  );
}
