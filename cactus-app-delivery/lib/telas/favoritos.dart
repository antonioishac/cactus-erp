import 'package:flutter/material.dart';

import '../api.dart';
import '../estado.dart';
import '../models.dart';
import '../widgets.dart';
import 'produto.dart';

class TelaFavoritos extends StatelessWidget {
  const TelaFavoritos(this.estado, {super.key});
  final Estado estado;

  /// Produto que saiu do cardápio (404) só não aparece; sem rede, o erro sobe.
  Future<List<Produto>> _buscar() async {
    final achados = await Future.wait([
      for (final id in estado.favoritos)
        () async {
          try {
            return Produto.de(await estado.api.get('${estado.api.vitrine}/produtos/$id'));
          } on ApiException catch (e) {
            if (e.status != 404) rethrow;
            return null;
          }
        }(),
    ]);
    return achados.nonNulls.toList();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Favoritos')),
    body: ListenableBuilder(
      listenable: estado,
      builder: (context, _) => Carregar<List<Produto>>(
        key: ValueKey(estado.favoritos.join(',')),
        busca: _buscar,
        vazio: 'Toque no coração de um produto para guardar aqui.',
        tela: (produtos) => ListView(
          physics: const AlwaysScrollableScrollPhysics(),
          children: [
            for (final p in produtos)
              ListaProduto(estado, p, aoTocar: () => abrir(context, TelaProduto(estado, p.id))),
          ],
        ),
      ),
    ),
  );
}
