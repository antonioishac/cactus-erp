import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';

import 'api.dart';
import 'estado.dart';
import 'telas/carrinho.dart';
import 'telas/inicio.dart';
import 'telas/pedidos.dart';
import 'telas/perfil.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(App(Estado(Api(), CofreSeguro())));
}

class App extends StatefulWidget {
  const App(this.estado, {super.key});
  final Estado estado;

  @override
  State<App> createState() => _AppState();
}

class _AppState extends State<App> {
  Color _cor = const Color(0xFF2E7D32);
  String _nome = 'Delivery';

  @override
  void initState() {
    super.initState();
    widget.estado.iniciar();
    _tema();
  }

  /// White label: nome e cor vêm da loja; sem rede fica o padrão.
  Future<void> _tema() async {
    final api = widget.estado.api;
    try {
      final loja = await api.get(api.vitrine);
      var hex = loja['corPrimaria'] as String?;
      try {
        hex = (await api.get('${api.vitrine}/tema'))['cores']?['primaria'] ?? hex;
      } on ApiException {
        // vale a cor do cadastro da loja
      }
      final cor = int.tryParse((hex ?? '').replaceFirst('#', ''), radix: 16);
      if (!mounted) return;
      setState(() {
        _nome = loja['nome'] ?? _nome;
        if (cor != null) _cor = Color(0xFF000000 | cor);
      });
    } on ApiException {
      // as telas mostram o erro com "tentar de novo"
    }
  }

  @override
  Widget build(BuildContext context) => MaterialApp(
    title: _nome,
    debugShowCheckedModeBanner: false,
    theme: ThemeData(colorSchemeSeed: _cor),
    darkTheme: ThemeData(colorSchemeSeed: _cor, brightness: Brightness.dark),
    locale: const Locale('pt', 'BR'),
    supportedLocales: const [Locale('pt', 'BR')],
    localizationsDelegates: GlobalMaterialLocalizations.delegates,
    home: Base(widget.estado, _nome),
  );
}

class Base extends StatefulWidget {
  const Base(this.estado, this.nome, {super.key});
  final Estado estado;
  final String nome;

  @override
  State<Base> createState() => _BaseState();
}

class _BaseState extends State<Base> {
  int _aba = 0;

  @override
  Widget build(BuildContext context) {
    final e = widget.estado;
    return ListenableBuilder(
      listenable: e,
      builder: (context, _) => Scaffold(
        appBar: AppBar(title: Text([widget.nome, 'Carrinho', 'Meus pedidos', 'Perfil'][_aba])),
        body: switch (_aba) {
          0 => TelaInicio(e),
          1 => TelaCarrinho(e),
          2 => TelaPedidos(e, irParaCarrinho: () => setState(() => _aba = 1)),
          _ => TelaPerfil(e),
        },
        bottomNavigationBar: NavigationBar(
          selectedIndex: _aba,
          onDestinationSelected: (i) => setState(() => _aba = i),
          destinations: [
            const NavigationDestination(icon: Icon(Icons.storefront), label: 'Início'),
            NavigationDestination(
              icon: Badge.count(count: e.itens, isLabelVisible: e.itens > 0, child: const Icon(Icons.shopping_cart)),
              label: 'Carrinho',
            ),
            const NavigationDestination(icon: Icon(Icons.receipt_long), label: 'Pedidos'),
            const NavigationDestination(icon: Icon(Icons.person), label: 'Perfil'),
          ],
        ),
      ),
    );
  }
}
