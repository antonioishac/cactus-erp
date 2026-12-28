# Publicação na Play Store e App Store (um app por lojista)

Cada lojista publica na **própria** conta de desenvolvedor (ou convida a equipe como usuária dela). As lojas
costumam recusar muitos apps iguais enviados por uma única conta. Regras, prazos e telas dos consoles mudam:
confira a documentação oficial no dia da publicação.

## 0. Antes de começar
- Servidor público com HTTPS; loja criada, ativa e com produtos.
- Política de privacidade e termos revisados por advogado e publicados em URL pública (modelos nesta pasta).
- URL de exclusão de conta: a página `/meus-pedidos` do site da loja (Meus dados e privacidade). No app: Perfil → Excluir minha conta.
- Contas: Google Play Console e Apple Developer Program (pagas). Empresa: a Apple e o Google pedem o número D-U-N-S.
- Ferramentas: Flutter, Python 3 com Pillow, JDK e Android SDK; para iOS, um Mac com Xcode (ou build na nuvem com macOS).

## 1. Configurar o lojista
Copie `lojas/exemplo.json` para `lojas/<slug>.json`:

| Campo | Observação |
|---|---|
| `nome` | nome sob o ícone, até 30 caracteres |
| `applicationId` / `bundleId` | domínio invertido do lojista; **não mudam depois de publicados** |
| `subdominio`, `apiUrl` | loja virtual do lojista; `https://` obrigatório |
| `corPrimaria`, `corFundo` | ícone e splash; as cores de dentro do app vêm do cadastro da loja |
| `logo` | PNG quadrado (1024×1024), caminho relativo a `lojas/`; `null` usa o ícone padrão |
| `versao` | `1.2.3+4`; o número depois do `+` precisa subir a cada envio |

O lojista precisa ter o direito de usar a marca do logo.
`python tool/loja.py aplicar <slug>` permite conferir no emulador (rode `aplicar padrao` depois; não commite o resultado).

## 2. Android
1. Criar a chave de upload (uma por lojista, guardada fora do repositório, com cópia de segurança):
   `keytool -genkeypair -v -keystore <caminho>/<slug>-upload.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload`
2. Criar `android/key.<slug>.properties` (ignorado pelo git; nunca commitar nem enviar por e-mail):
   ```
   storeFile=C:/chaves/<slug>-upload.jks
   storePassword=...
   keyAlias=upload
   keyPassword=...
   ```
3. `python tool/loja.py build <slug> android` → `build/app/outputs/bundle/release/app-release.aab`.
4. Play Console: criar app (pt-BR, gratuito) → ativar **Assinatura de apps do Google Play**.
5. Preencher "Conteúdo do app": política de privacidade, anúncios (não), acesso ao app (instruções e usuário de
   teste para o revisor), classificação de conteúdo, público-alvo, segurança dos dados e URL de exclusão de conta.
6. Ficha (`FICHA-LOJAS.md`), teste interno e depois produção. Conta **pessoal** nova exige um teste fechado com um
   número mínimo de testadores antes da produção.

## 3. iOS (no Mac)
1. developer.apple.com: registrar o Bundle ID. App Store Connect: criar o app com o mesmo ID.
2. `flutter pub get`, `python tool/loja.py aplicar <slug>`, abrir `ios/Runner.xcworkspace` e em Signing &
   Capabilities escolher o Team do lojista (assinatura automática). Não commitar o Team nem certificados.
3. `python tool/loja.py build <slug> ios` → `build/ios/ipa/`. Enviar com o app Transporter ou pelo Xcode.
4. App Store Connect: privacidade do app, classificação etária, capturas, notas para o revisor (como entrar, pois
   o acesso é por link enviado ao e-mail: forneça um meio de o revisor receber esse link).
5. TestFlight e depois "Enviar para revisão".
- Conferir no relatório de envio se a Apple pede manifesto de privacidade (`PrivacyInfo.xcprivacy`) no app.
- `ITSAppUsesNonExemptEncryption=false` já está no `Info.plist` (só HTTPS).

## 4. Permissões e dados
- Android (release): somente `INTERNET`. iOS: nenhuma permissão com texto de uso.
- Ao ligar push (Firebase) ou SDK de cartão: revisar permissões, política, "segurança dos dados" e privacidade do app.

## 5. Antes de cada envio
`flutter analyze`, `flutter test`, pedido completo em aparelho real (catálogo → PIX → acompanhamento),
exclusão de conta, links da política, versão incrementada.
