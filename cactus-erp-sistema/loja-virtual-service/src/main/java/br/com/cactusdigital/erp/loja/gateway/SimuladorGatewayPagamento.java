package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Provedor de mentira para desenvolvimento/testes e para validar o fluxo antes de contratar o Mercado Pago: gera
 * referência e código fictícios, e o "webhook" é um JSON {@code {"referencia":"...","status":"APROVADO|RECUSADO"}}
 * assinado com HMAC-SHA256 (hex) usando o segredo configurado. Em produção deve ser trocado por um provedor real.
 */
@Component
@RequiredArgsConstructor
public class SimuladorGatewayPagamento implements GatewayPagamento {

    public static final String NOME = "SIMULADOR";

    private final ObjectMapper objectMapper;

    static final String SEGREDO_DEV = "segredo-local-dev";

    private final Environment ambiente;

    @Value("${cactus.loja.pagamento.webhook-secret:" + SEGREDO_DEV + "}")
    private String segredo;

    /** Com o segredo do repositório, qualquer comprador assinaria o aviso de "pago" do próprio pedido. */
    @PostConstruct
    void recusarSegredoDeDesenvolvimentoEmProducao() {
        if (ambiente.acceptsProfiles(Profiles.of("prod")) && (SEGREDO_DEV.equals(segredo) || segredo.length() < 24)) {
            throw new IllegalStateException(
                    "Perfil prod: defina CACTUS_LOJA_PAGAMENTO_WEBHOOK_SECRET com pelo menos 24 caracteres.");
        }
    }

    @Override
    public String nome() {
        return NOME;
    }

    @Override
    public Cobranca criarCobranca(Long pedidoId, FormaPagamentoLoja forma, BigDecimal valor) {
        String referencia = "SIM-" + UUID.randomUUID();
        return new Cobranca(referencia, "SIMULADO|" + forma + "|" + valor.toPlainString() + "|" + referencia);
    }

    /** Referências começando por {@code SIM-FALHA} simulam um gateway que recusa o reembolso (para testes). */
    @Override
    public void reembolsar(String referenciaExterna, BigDecimal valor) {
        if (referenciaExterna.startsWith("SIM-FALHA")) {
            throw new IllegalStateException("Gateway simulado recusou o reembolso");
        }
    }

    @Override
    public boolean assinaturaValida(WebhookRequest requisicao) {
        String assinatura = requisicao.cabecalho("X-Assinatura");
        String corpo = requisicao.corpo();
        if (assinatura == null || corpo == null) {
            return false;
        }
        byte[] esperado = hmac(corpo).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(esperado, assinatura.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public EventoPagamento interpretar(WebhookRequest requisicao) {
        try {
            JsonNode json = objectMapper.readTree(requisicao.corpo());
            String referencia = json.path("referencia").asText(null);
            String status = json.path("status").asText("");
            if (referencia == null || referencia.isBlank()) {
                return null;
            }
            return switch (status) {
                case "APROVADO" -> new EventoPagamento(referencia, Resultado.APROVADO);
                case "RECUSADO" -> new EventoPagamento(referencia, Resultado.RECUSADO);
                default -> null;
            };
        } catch (Exception e) {
            return null;
        }
    }

    /** Assinatura que o provedor (ou um teste) deve enviar para este corpo. */
    public String assinar(String corpo) {
        return hmac(corpo);
    }

    private String hmac(String corpo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(corpo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("HMAC-SHA256 indisponível", e);
        }
    }
}
