# Push e marketing no app de delivery (APP-09, ampliado em 2026-12-28)

Pedido do usuário: notificações push de status do pedido, promoções e todas as possibilidades de marketing.
Complementa `app-delivery.md`.

## Princípios
- **Transacional** (status do pedido, pagamento) é separado de **marketing**. Marketing só com consentimento
  explícito (opt-in, desligado por padrão), revogável no app, com data do consentimento (LGPD e regras das lojas).
- Provedor atrás de interface `EnviadorPush`: `SIMULADOR` (padrão, só registra) e `FCM` (Firebase HTTP v1,
  cobre Android e iOS), desligado até existir credencial. Credencial só por arquivo/variável fora do git.
- Envio por outbox (mesmo padrão das notificações de e-mail), idempotente, com novas tentativas. Token
  inválido é desativado. Nada de dado pessoal no texto da notificação.
- Limites de marketing por cliente (padrão: 1 por dia, 3 por semana) e janela de silêncio (padrão 21h-9h).

## Possibilidades
| Grupo | Itens |
|---|---|
| Pedido | recebido, pago, pagamento recusado/expirado, em preparo, pronto para retirada, saiu para entrega, entregue (com pedido de avaliação), cancelado, reembolsado |
| Campanhas | enviar agora ou agendar; texto, imagem, destino (produto, categoria, promoção, cupom); segmentos: todos, compraram nos últimos N dias, inativos há N dias, ticket médio, categoria comprada, bairro, aniversariantes (se houver data) |
| Automações | carrinho abandonado, cliente inativo, primeira compra (boas-vindas), pós-entrega (avaliar), aniversário, cupom perto de vencer, favorito em promoção, produto voltou ao estoque |
| Retenção (depois) | fidelidade por pontos ou selos, cashback, indique um amigo |
| No app | central de notificações (lidas/não lidas), banners, preferências por tipo |
| Medição | enviados, falhas, abertos, pedidos atribuídos (abertura até 24 h antes), receita por campanha, descadastros |

## Contrato (`/api/v1/vitrine/{subdominio}/push`)
Cabeçalho de sessão do cliente igual ao de `ContaClienteController` quando houver login.
- `POST /dispositivos` `{ "token", "plataforma": "ANDROID"|"IOS", "aceitaMarketing": false }` → 200
  `{ "dispositivoId", "aceitaMarketing" }`. Sem login o aparelho fica anônimo; com login, liga ao cliente.
- `PUT /dispositivos/{dispositivoId}/preferencias` `{ "token", "aceitaMarketing": true }` (o token prova a posse).
- `DELETE /dispositivos/{dispositivoId}` `{ "token" }` (sair ou desativar).
- `GET /notificacoes?dispositivoId=&token=` → `[ { "id", "titulo", "texto", "imagemUrl", "destinoTipo":
  "PEDIDO"|"PRODUTO"|"CATEGORIA"|"PROMOCAO"|"CUPOM"|"NENHUM", "destinoId", "criadaEm", "lidaEm" } ]`
- `POST /notificacoes/{id}/aberta` `{ "dispositivoId", "token" }`.
- Carga do push (FCM `data`): `notificacaoId`, `destinoTipo`, `destinoId`.

Admin (ERP, autenticado, por loja): campanhas (criar, agendar, cancelar, testar em um aparelho, métricas),
automações (ligar/desligar, texto, prazo) e limites.

## Fatias
- [x] PUSH-1 Backend: dispositivos, preferências, central, outbox, `SIMULADOR`, push de status do pedido (V46).
  Só aparelhos logados recebem status (compra como visitante não liga o aparelho a ninguém).
- [x] PUSH-2 App: registro, consentimento, central, preferências, abrir no destino. Provedor em `lib/push.dart`
  (`SemPush` por padrão; `PUSH_SIMULADO=true` para testar). `CUPOM` abre o carrinho e `PEDIDO` a aba de pedidos.
- [x] PUSH-3 Campanhas com segmentos, agendamento, limites e métricas (V47; tela em `/loja-virtual/campanhas-app`).
  Fuso único `America/Sao_Paulo`; aniversariantes ficam de fora (não há data de nascimento); sair da conta apaga o
  histórico do aparelho, inclusive das métricas.
- [x] PUSH-4 Automações (carrinho abandonado, inativo, boas-vindas, avaliação, cupom vencendo) (V48; mesma tela das
  campanhas). Contam nos limites junto com as campanhas; cada ocorrência sai uma vez. Carrinho só é ligado ao
  comprador logado (o app envia a sessão ao adicionar item) ou que informou o e-mail.
- [ ] PUSH-5 Adaptador FCM e configuração do Firebase no app (depende do projeto Firebase e, no iOS, de
  chave APNs da conta Apple).
- [x] PUSH-6 Fidelidade (pontos e selos), cashback e indique um amigo (V51; desligado por padrão, por loja; tela
  `/loja-virtual/fidelidade`). Saldo com extrato imutável e conta travada; ganho na entrega, estorno em
  cancelamento/devolução; gasto só pelo comprador logado, abatendo como desconto (total mínimo R$ 1). Sem validade dos
  saldos. Saldo como desconto na nota é decisão fiscal a confirmar com o contador.
