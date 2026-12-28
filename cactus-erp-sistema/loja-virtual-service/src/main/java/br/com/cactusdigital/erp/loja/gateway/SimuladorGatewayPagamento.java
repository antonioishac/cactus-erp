package br.com.cactusdigital.erp.loja.gateway;

import br.com.cactusdigital.erp.loja.entity.FormaPagamentoLoja;
import br.com.cactusdigital.erp.loja.pagamento.boleto.BoletoBancario;
import br.com.cactusdigital.erp.loja.pagamento.pix.PixBrCode;
import java.time.LocalDate;
import java.time.ZoneId;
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

    /** Chave PIX fictícia (aleatória) do recebedor simulado — em produção vem do provedor real. */
    @Value("${cactus.loja.pagamento.simulador.pix-chave:9f3b2a60-1c11-4a52-8b0e-5d7c2a1f3e90}")
    private String pixChave;

    @Value("${cactus.loja.pagamento.simulador.pix-cidade:SAO PAULO}")
    private String pixCidade;

    @Value("${cactus.loja.pagamento.webhook-secret:" + SEGREDO_DEV + "}")
    private String segredo;

    /**
     * Com o segredo do repositório (ou um curto), qualquer comprador assinaria o aviso de "pago" do próprio pedido. Só
     * os profiles dev e test dispensam segredo próprio; o endpoint de webhook do simulador existe mesmo com outro
     * gateway ativo.
     */
    @PostConstruct
    void recusarSegredoDeDesenvolvimentoEmProducao() {
        if (!ambiente.acceptsProfiles(Profiles.of("dev", "test")) && (SEGREDO_DEV.equals(segredo) || segredo.length() < 24)) {
            throw new IllegalStateException(
                    "Fora de dev/test: defina CACTUS_LOJA_PAGAMENTO_WEBHOOK_SECRET com pelo menos 24 caracteres.");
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

    /**
     * PIX: payload BR Code real (CRC16 válido) com a chave simulada; boleto: linha digitável com DV válidos; cartão:
     * aprovado na hora, salvo finais de teste ({@code 0002} recusa, {@code 0051} saldo insuficiente, {@code 0005}
     * cartão bloqueado).
     */
    @Override
    public ResultadoCobranca cobrar(SolicitacaoCobranca s) {
        String referencia = "SIM-" + UUID.randomUUID();
        return switch (s.forma()) {
            case PIX -> {
                String txid = ("CACTUS" + s.pedidoId() + referencia.substring(4).replace("-", "")).substring(0, 25);
                yield ResultadoCobranca.pendente(referencia,
                        PixBrCode.gerar(pixChave, s.nomeLoja(), pixCidade, s.valor(), txid));
            }
            case BOLETO -> {
                LocalDate vencimento = s.expiraEm().atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate();
                String campoLivre = String.format("%04d%02d%019d", 1234, 17, s.pedidoId() % 10_000_000_000_000_000L);
                yield ResultadoCobranca.pendente(referencia,
                        BoletoBancario.emitir("999", campoLivre, s.valor(), vencimento).linhaDigitavel());
            }
            case CARTAO_CREDITO -> {
                String final4 = s.cartaoFinal() == null ? "" : s.cartaoFinal();
                String motivo = switch (final4) {
                    case "0002" -> "Cartão recusado pelo emissor";
                    case "0051" -> "Saldo ou limite insuficiente";
                    case "0005" -> "Cartão bloqueado — contate o emissor";
                    default -> null;
                };
                yield motivo == null
                        ? new ResultadoCobranca(referencia, "SIMULADO|CARTAO|" + s.cartaoBandeira() + "|" + final4 + "|" + s.parcelas() + "x",
                                ResultadoCobranca.Situacao.APROVADO, null)
                        : new ResultadoCobranca(referencia, null, ResultadoCobranca.Situacao.RECUSADO, motivo);
            }
            case DINHEIRO, MAQUININHA -> throw new IllegalStateException("Pago na entrega; não há cobrança");
        };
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
