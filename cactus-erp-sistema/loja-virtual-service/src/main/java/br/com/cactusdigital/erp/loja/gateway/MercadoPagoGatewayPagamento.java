package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Adaptador do Mercado Pago (API de Pagamentos, Checkout Transparente) para a porta {@link GatewayPagamento}.
 *
 * <p><b>ATENÇÃO — não validado contra o ambiente real.</b> Esta classe foi escrita a partir da documentação pública
 * do Mercado Pago e testada apenas contra um servidor simulado ({@code MockRestServiceServer}); não houve acesso a
 * credenciais nem ao sandbox. Antes de ativar em produção, validar ponta a ponta no sandbox (criação, webhook com
 * assinatura real, reembolso) e conferir a versão atual da documentação.
 *
 * <p>Ligado só com {@code cactus.loja.pagamento.mercado-pago.enabled=true}; para ser o gateway efetivo, também
 * {@code cactus.loja.pagamento.gateway=MERCADO_PAGO}. Propriedades: {@code access-token}, {@code webhook-secret},
 * {@code base-url}, {@code notification-url}, {@code payer-email-padrao}. Nenhuma credencial é versionada.
 *
 * <p>Cobertura: PIX completo (QR Code copia-e-cola em {@code codigoPagamento}); boleto básico (a API exige dados do
 * pagador — CPF/endereço — que a porta ainda não carrega, então tende a ser recusado); cartão exige token gerado no
 * navegador pelo SDK JS do MP e não é suportado por esta porta ({@link UnsupportedOperationException}).
 * O pagador usa um e-mail padrão configurável porque a porta não traz dados do comprador.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "cactus.loja.pagamento.mercado-pago.enabled", havingValue = "true")
public class MercadoPagoGatewayPagamento implements GatewayPagamento {

    public static final String NOME = "MERCADO_PAGO";

    private static final DateTimeFormatter VENCIMENTO =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSxxx").withZone(ZoneId.of("America/Sao_Paulo"));

    private final RestClient client;
    private final ObjectMapper objectMapper;
    private final String webhookSecret;
    private final String notificationUrl;
    private final String payerEmailPadrao;

    @Autowired
    public MercadoPagoGatewayPagamento(
            ObjectProvider<RestClient.Builder> builderProvider, ObjectMapper objectMapper,
            @Value("${cactus.loja.pagamento.mercado-pago.access-token:}") String accessToken,
            @Value("${cactus.loja.pagamento.mercado-pago.webhook-secret:}") String webhookSecret,
            @Value("${cactus.loja.pagamento.mercado-pago.base-url:https://api.mercadopago.com}") String baseUrl,
            @Value("${cactus.loja.pagamento.mercado-pago.notification-url:}") String notificationUrl,
            @Value("${cactus.loja.pagamento.mercado-pago.payer-email-padrao:comprador@cactusdigital.com.br}")
            String payerEmailPadrao) {
        this(builderProvider.getIfAvailable(RestClient::builder), objectMapper, accessToken, webhookSecret, baseUrl,
                notificationUrl, payerEmailPadrao);
    }

    /** Construtor para testes (permite vincular um {@code MockRestServiceServer} ao builder). */
    public MercadoPagoGatewayPagamento(RestClient.Builder builder, ObjectMapper objectMapper, String accessToken,
            String webhookSecret, String baseUrl, String notificationUrl, String payerEmailPadrao) {
        this.client = builder.baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + accessToken)
                .build();
        this.objectMapper = objectMapper;
        this.webhookSecret = webhookSecret;
        this.notificationUrl = notificationUrl;
        this.payerEmailPadrao = payerEmailPadrao;
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public ResultadoCobranca cobrar(SolicitacaoCobranca solicitacao) {
        Cobranca c = criar(solicitacao.pedidoId(), solicitacao.forma(), solicitacao.valor(), solicitacao.expiraEm());
        return ResultadoCobranca.pendente(c.referenciaExterna(), c.codigoPagamento());
    }

    @Override
    public Cobranca criarCobranca(Long pedidoId, FormaPagamentoLoja forma, BigDecimal valor) {
        return criar(pedidoId, forma, valor, null);
    }

    private Cobranca criar(Long pedidoId, FormaPagamentoLoja forma, BigDecimal valor, Instant expiraEm) {
        String metodo = switch (forma) {
            case PIX -> "pix";
            case BOLETO -> "bolbradesco";
            case CARTAO_CREDITO -> throw new UnsupportedOperationException(
                    "Cartão no Mercado Pago exige token gerado no navegador (SDK JS); não suportado nesta porta");
            case DINHEIRO, MAQUININHA -> throw new UnsupportedOperationException("Pago na entrega; não há cobrança");
        };
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("transaction_amount", valor.setScale(2, RoundingMode.HALF_UP));
        corpo.put("description", "Pedido " + pedidoId);
        corpo.put("payment_method_id", metodo);
        corpo.put("external_reference", String.valueOf(pedidoId));
        corpo.put("payer", Map.of("email", payerEmailPadrao));
        if (expiraEm != null) {
            // Sem isto o PIX continuaria pagável no MP depois de expirado aqui. O MP exige ao menos 30 minutos para PIX;
            // com validade menor o pagamento tardio é aceito ou reembolsado pela conciliação.
            Instant minimo = Instant.now().plus(Duration.ofMinutes(31));
            corpo.put("date_of_expiration", VENCIMENTO.format(expiraEm.isBefore(minimo) ? minimo : expiraEm));
        }
        if (notificationUrl != null && !notificationUrl.isBlank()) {
            corpo.put("notification_url", notificationUrl);
        }
        JsonNode resposta = client.post().uri("/v1/payments")
                .header("X-Idempotency-Key", UUID.randomUUID().toString())
                .header("Content-Type", "application/json")
                .body(objectMapper.writeValueAsString(corpo))
                .retrieve().body(JsonNode.class);
        String id = resposta == null ? "" : resposta.path("id").asString("");
        if (id.isBlank()) {
            throw new IllegalStateException("Resposta do Mercado Pago sem id de pagamento");
        }
        String codigo = forma == FormaPagamentoLoja.PIX
                ? resposta.path("point_of_interaction").path("transaction_data").path("qr_code").asString(null)
                : resposta.path("transaction_details").path("external_resource_url").asString(null);
        return new Cobranca(id, codigo);
    }

    @Override
    public void reembolsar(String referenciaExterna, BigDecimal valor) {
        // Chave determinística: repetir o mesmo reembolso (retry) não devolve o dinheiro duas vezes.
        reembolsar(referenciaExterna, valor, "refund-" + referenciaExterna + "-" + valor.setScale(2, RoundingMode.HALF_UP).toPlainString());
    }

    @Override
    public void reembolsar(String referenciaExterna, BigDecimal valor, String chaveIdempotencia) {
        BigDecimal v = valor.setScale(2, RoundingMode.HALF_UP);
        client.post().uri("/v1/payments/{id}/refunds", referenciaExterna)
                .header("X-Idempotency-Key", chaveIdempotencia)
                .header("Content-Type", "application/json")
                .body(objectMapper.writeValueAsString(Map.of("amount", v)))
                .retrieve().toBodilessEntity();
    }

    /**
     * Valida {@code x-signature} ({@code ts=...,v1=...}): HMAC-SHA256 (hex) do manifest
     * {@code id:<data.id>;request-id:<x-request-id>;ts:<ts>;} com o segredo do webhook. Partes ausentes saem do manifest.
     */
    @Override
    public boolean assinaturaValida(WebhookRequest requisicao) {
        if (webhookSecret == null || webhookSecret.isBlank()) {
            return false;
        }
        String cabecalho = requisicao.cabecalho("x-signature");
        if (cabecalho == null) {
            return false;
        }
        String ts = null;
        String v1 = null;
        for (String parte : cabecalho.split(",")) {
            String[] kv = parte.trim().split("=", 2);
            if (kv.length == 2) {
                if (kv[0].equals("ts")) {
                    ts = kv[1];
                } else if (kv[0].equals("v1")) {
                    v1 = kv[1];
                }
            }
        }
        if (ts == null || ts.isBlank() || v1 == null || v1.isBlank()) {
            return false;
        }
        StringBuilder manifest = new StringBuilder();
        String dataId = idDoPagamento(requisicao);
        if (dataId != null) {
            // O MP minusculiza ids alfanuméricos no manifest.
            manifest.append("id:").append(dataId.toLowerCase()).append(';');
        }
        String requestId = requisicao.cabecalho("x-request-id");
        if (requestId != null && !requestId.isBlank()) {
            manifest.append("request-id:").append(requestId).append(';');
        }
        manifest.append("ts:").append(ts).append(';');
        byte[] esperado = hmac(manifest.toString()).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(esperado, v1.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    /**
     * O webhook só avisa "o pagamento X mudou"; o status real vem de {@code GET /v1/payments/{id}}. approved →
     * APROVADO; rejected/cancelled → RECUSADO; demais (pending, in_process, refunded...) → {@code null}.
     */
    @Override
    public EventoPagamento interpretar(WebhookRequest requisicao) {
        try {
            JsonNode corpo = objectMapper.readTree(requisicao.corpo());
            String tipo = corpo.path("type").asString(requisicao.parametro("type"));
            if (tipo != null && !tipo.equals("payment")) {
                return null;
            }
            String id = idDoPagamento(requisicao);
            if (id == null || id.isBlank()) {
                return null;
            }
            JsonNode pagamento = client.get().uri("/v1/payments/{id}", id).retrieve().body(JsonNode.class);
            String referencia = pagamento == null ? "" : pagamento.path("id").asString("");
            if (referencia.isBlank()) {
                return null;
            }
            return switch (pagamento.path("status").asString("")) {
                case "approved" -> new EventoPagamento(referencia, Resultado.APROVADO);
                case "rejected", "cancelled" -> new EventoPagamento(referencia, Resultado.RECUSADO);
                default -> null;
            };
        } catch (Exception e) {
            log.warn("Não foi possível interpretar o webhook do Mercado Pago", e);
            return null;
        }
    }

    /** {@code data.id} vem na query string; se faltar, cai para {@code data.id} do corpo. */
    private String idDoPagamento(WebhookRequest requisicao) {
        String id = requisicao.parametro("data.id");
        if (id != null && !id.isBlank()) {
            return id;
        }
        try {
            return objectMapper.readTree(requisicao.corpo()).path("data").path("id").asString(null);
        } catch (Exception e) {
            return null;
        }
    }

    private String hmac(String texto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponível", e);
        }
    }
}
