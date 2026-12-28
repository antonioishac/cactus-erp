# Cactus Delivery (Flutter, Android e iOS)

App de delivery white label: um canal da `loja-virtual-service` (`/api/v1/vitrine/{subdominio}`). Especificação em `docs/claude/app-delivery.md`.

```bash
flutter pub get
flutter run --dart-define=API_URL=http://10.0.2.2:8092 --dart-define=LOJA_SUBDOMINIO=minhaloja
flutter analyze && flutter test
flutter build appbundle --dart-define=API_URL=https://api.exemplo.com --dart-define=LOJA_SUBDOMINIO=minhaloja
```

- Push: desligado até haver projeto Firebase (PUSH-5); `--dart-define=PUSH_SIMULADO=true` registra um token local no backend.
- `API_URL`: emulador Android usa `10.0.2.2`; simulador iOS usa `localhost`; aparelho físico usa o IP do computador.
- Em produção a API precisa ser HTTPS (HTTP só é liberado no Android em debug e, no iOS, na rede local).
- Cor e nome dentro do app vêm da loja. Nome do ícone, ícone, splash e `applicationId`/bundle id vêm de
  `lojas/<slug>.json` (`python tool/loja.py build <slug> android|ios`). Publicação: `publicacao/GUIA-PUBLICACAO.md`.
- Pagamento: somente PIX. O app não coleta dados de cartão. Tokens ficam no armazenamento seguro do aparelho.
- iOS exige um Mac para compilar; Android exige o SDK com as licenças aceitas.
