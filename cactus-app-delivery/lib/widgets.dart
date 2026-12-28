import 'package:flutter/material.dart';

import 'api.dart';
import 'estado.dart';
import 'models.dart';
import 'util.dart';

/// Carrega dados com estados de carregando, erro/offline (tentar de novo), vazio e puxar para atualizar.
class Carregar<T> extends StatefulWidget {
  const Carregar({super.key, required this.busca, required this.tela, this.vazio});
  final Future<T> Function() busca;
  final Widget Function(T dados) tela;
  final String? vazio;

  @override
  State<Carregar<T>> createState() => _CarregarState<T>();
}

class _CarregarState<T> extends State<Carregar<T>> {
  late Future<T> _f = widget.busca();

  Future<void> _recarregar() async {
    final f = widget.busca();
    setState(() {
      _f = f;
    });
    await f.then((_) {}, onError: (_) {});
  }

  @override
  Widget build(BuildContext context) => FutureBuilder<T>(
    future: _f,
    builder: (context, s) {
      if (s.connectionState != ConnectionState.done) return const Center(child: CircularProgressIndicator());
      if (s.hasError) {
        final e = s.error;
        return Aviso(
          icone: e is ApiException && e.offline ? Icons.wifi_off : Icons.error_outline,
          texto: e is ApiException ? e.mensagem : 'Algo deu errado.',
          acao: _recarregar,
        );
      }
      final d = s.data as T;
      if (widget.vazio != null && d is List && d.isEmpty) {
        return Aviso(icone: Icons.inbox_outlined, texto: widget.vazio!, acao: _recarregar);
      }
      return RefreshIndicator(onRefresh: _recarregar, child: widget.tela(d));
    },
  );
}

class Aviso extends StatelessWidget {
  const Aviso({super.key, required this.icone, required this.texto, this.acao});
  final IconData icone;
  final String texto;
  final VoidCallback? acao;

  @override
  Widget build(BuildContext context) => Center(
    child: SingleChildScrollView(
      padding: const EdgeInsets.all(32),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(icone, size: 48, color: Theme.of(context).colorScheme.outline),
          const SizedBox(height: 12),
          Text(texto, textAlign: TextAlign.center),
          if (acao != null) TextButton(onPressed: acao, child: const Text('Tentar de novo')),
        ],
      ),
    ),
  );
}

/// Faixa exibida quando a loja está fechada (nada quando aberta ou ainda não consultada).
class FaixaFechada extends StatelessWidget {
  const FaixaFechada(this.estado, {super.key});
  final Estado estado;

  @override
  Widget build(BuildContext context) => ListenableBuilder(
    listenable: estado,
    builder: (context, _) => estado.fechada
        ? Card(
            color: Theme.of(context).colorScheme.errorContainer,
            child: ListTile(
              leading: const Icon(Icons.schedule),
              title: Text(textoFechada(estado.loja!.proximaAbertura)),
            ),
          )
        : const SizedBox.shrink(),
  );
}

class Imagem extends StatelessWidget {
  const Imagem(this.url, {super.key, this.tamanho});
  final String? url;
  final double? tamanho;

  @override
  Widget build(BuildContext context) {
    final falta = SizedBox(width: tamanho, height: tamanho, child: const Icon(Icons.image_outlined));
    return url == null
        ? falta
        : Image.network(url!, width: tamanho, height: tamanho, fit: BoxFit.cover, errorBuilder: (_, _, _) => falta);
  }
}

void avisar(BuildContext context, String texto) =>
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(content: Text(texto)));

/// Botão que trava enquanto a ação roda (sem toque duplo) e mostra o erro da API.
class BotaoAcao extends StatefulWidget {
  const BotaoAcao(this.rotulo, this.acao, {super.key});
  final String rotulo;
  final Future<void> Function()? acao;

  @override
  State<BotaoAcao> createState() => _BotaoAcaoState();
}

class _BotaoAcaoState extends State<BotaoAcao> {
  bool _ocupado = false;

  Future<void> _tocar() async {
    setState(() => _ocupado = true);
    try {
      await widget.acao!();
    } on ApiException catch (e) {
      if (mounted) avisar(context, e.mensagem);
    } finally {
      if (mounted) setState(() => _ocupado = false);
    }
  }

  @override
  Widget build(BuildContext context) => FilledButton(
    onPressed: _ocupado || widget.acao == null ? null : _tocar,
    child: _ocupado
        ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
        : Text(widget.rotulo),
  );
}

void abrir(BuildContext context, Widget tela) => Navigator.of(context).push(MaterialPageRoute(builder: (_) => tela));

/// Linha de produto do cardápio.
class ListaProduto extends StatelessWidget {
  const ListaProduto(this.estado, this.produto, {super.key, required this.aoTocar});
  final Estado estado;
  final Produto produto;
  final VoidCallback aoTocar;

  @override
  Widget build(BuildContext context) => ListTile(
    leading: Imagem(
      produto.imagens.isEmpty ? null : estado.api.url('${estado.api.vitrine}/imagens/${produto.imagens.first}'),
      tamanho: 56,
    ),
    title: Text(produto.nome),
    subtitle: Text(produto.disponivel ? moeda(produto.preco) : 'Indisponível'),
    trailing: const Icon(Icons.chevron_right),
    onTap: aoTocar,
  );
}
