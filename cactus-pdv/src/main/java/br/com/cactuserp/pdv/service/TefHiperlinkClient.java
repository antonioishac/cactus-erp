package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.PdvCaixa;
import br.com.cactuserp.pdv.entity.PdvConfiguracao;
import br.com.cactuserp.pdv.repository.PdvConfiguracaoRepository;
import br.com.cactuserp.pdv.service.tef.ClienteTef;
import br.com.cactuserp.pdv.service.tef.RespostaTef;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * {@link ClienteTef} real sobre HTTP local ("TEF Hiperlink").
 *
 * <p><b>CONTRATO NÃO HOMOLOGADO.</b> "Hiperlink" não é um protocolo único (PayGo Web, CliSiTef e as APIs de
 * Stone/Cielo/Rede/GetNet têm formatos distintos, e o kit oficial de SiTef/PayGo é uma DLL nativa — ver
 * {@code TEF.md}). Este cliente implementa o contrato PROPOSTO abaixo, que um agente/gateway local (ou um adaptador
 * JNA exposto em HTTP) precisa honrar. Nada aqui foi exercitado contra um TEF real.
 * <pre>
 * POST {base}/transacoes                 {referencia,tipo,valor,parcelas}  -> RespostaJson
 * POST {base}/transacoes/{ref}/confirmar -> 200 (idempotente)
 * POST {base}/transacoes/{ref}/desfazer  -> 200 (idempotente)
 * POST {base}/transacoes/{ref}/cancelar  {valor,nsu,nsuHost} -> RespostaJson
 * GET  {base}/transacoes/{ref}           -> 200 RespostaJson | 404 (host garante que não existe)
 * RespostaJson: {resultado:APROVADA|NEGADA|ERRO, nsu, nsuHost, autorizacao, bandeira, rede, codigoRetorno,
 *                mensagem, comprovanteLoja, comprovanteCliente}
 * </pre>
 * URL base: {@code cactus.pdv.tef.hiperlink.url} ou {@code PDV_CONFIGURACAO.TEF_HIPERLINK_URL}. Token opcional por
 * variável de ambiente {@code CACTUS_PDV_TEF_TOKEN} (nunca no código nem no banco).
 */
@Component
public class TefHiperlinkClient implements ClienteTef {

    private static final Logger LOGGER = LoggerFactory.getLogger(TefHiperlinkClient.class);

    private final PdvConfiguracaoRepository configuracaoRepository;
    private final SessaoPdv sessaoPdv;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${cactus.pdv.tef.hiperlink.url:}")
    private String urlFixa;
    @Value("${cactus.pdv.tef.hiperlink.token:}")
    private String token;
    @Value("${cactus.pdv.tef.hiperlink.timeout-transacao-segundos:120}")
    private long timeoutTransacaoSegundos;

    public TefHiperlinkClient(PdvConfiguracaoRepository configuracaoRepository, SessaoPdv sessaoPdv) {
        this.configuracaoRepository = configuracaoRepository;
        this.sessaoPdv = sessaoPdv;
    }

    @Override
    public String nome() {
        return "HIPERLINK";
    }

    @Override
    public RespostaTef efetuar(Solicitacao s) {
        try {
            ObjectNode corpo = mapper.createObjectNode();
            corpo.put("referencia", s.referencia());
            corpo.put("tipo", s.tipo().name());
            corpo.put("valor", s.valor());
            corpo.put("parcelas", s.parcelas());
            HttpResponse<String> r = enviar("POST", "/transacoes", corpo, Duration.ofSeconds(timeoutTransacaoSegundos));
            if (r.statusCode() / 100 != 2) {
                return RespostaTef.erro("TEF respondeu HTTP " + r.statusCode());
            }
            return lerResposta(r.body());
        } catch (HttpTimeoutException ex) {
            return RespostaTef.timeout("Tempo esgotado aguardando o TEF");
        } catch (Exception ex) {
            LOGGER.error("Falha ao efetuar transação TEF {}: {}", s.referencia(), ex.getMessage());
            return RespostaTef.erro("Falha de comunicação com o TEF: " + ex.getMessage());
        }
    }

    @Override
    public boolean confirmar(Referencia ref) {
        return operacaoSimples(ref, "confirmar");
    }

    @Override
    public boolean desfazer(Referencia ref) {
        return operacaoSimples(ref, "desfazer");
    }

    @Override
    public RespostaTef cancelar(Referencia ref) {
        try {
            ObjectNode corpo = mapper.createObjectNode();
            corpo.put("valor", ref.valor());
            corpo.put("nsu", ref.nsu());
            corpo.put("nsuHost", ref.nsuHost());
            HttpResponse<String> r = enviar("POST", "/transacoes/" + ref.referencia() + "/cancelar", corpo,
                    Duration.ofSeconds(timeoutTransacaoSegundos));
            return r.statusCode() / 100 == 2 ? lerResposta(r.body()) : RespostaTef.erro("TEF respondeu HTTP " + r.statusCode());
        } catch (HttpTimeoutException ex) {
            return RespostaTef.timeout("Tempo esgotado aguardando o TEF");
        } catch (Exception ex) {
            return RespostaTef.erro("Falha de comunicação com o TEF: " + ex.getMessage());
        }
    }

    @Override
    public Optional<RespostaTef> consultar(String referencia) throws TefIndisponivelException {
        try {
            HttpResponse<String> r = enviar("GET", "/transacoes/" + referencia, null, Duration.ofSeconds(15));
            if (r.statusCode() == 404) {
                return Optional.empty();
            }
            if (r.statusCode() / 100 != 2) {
                throw new TefIndisponivelException("TEF respondeu HTTP " + r.statusCode());
            }
            return Optional.of(lerResposta(r.body()));
        } catch (TefIndisponivelException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new TefIndisponivelException("Falha ao consultar o TEF: " + ex.getMessage(), ex);
        }
    }

    private boolean operacaoSimples(Referencia ref, String acao) {
        try {
            HttpResponse<String> r = enviar("POST", "/transacoes/" + ref.referencia() + "/" + acao, null, Duration.ofSeconds(30));
            return r.statusCode() / 100 == 2;
        } catch (Exception ex) {
            LOGGER.error("Falha em {} da transação TEF {}: {}", acao, ref.referencia(), ex.getMessage());
            return false;
        }
    }

    private HttpResponse<String> enviar(String metodo, String caminho, ObjectNode corpo, Duration timeout) throws Exception {
        String base = urlBase();
        if (base == null) {
            throw new IllegalStateException("TEF Hiperlink não configurado (URL ausente).");
        }
        HttpRequest.Builder b = HttpRequest.newBuilder().uri(URI.create(base.replaceAll("/+$", "") + caminho))
                .timeout(timeout).header("Content-Type", "application/json");
        if (token != null && !token.isBlank()) {
            b.header("Authorization", "Bearer " + token);
        }
        if ("GET".equals(metodo)) {
            b.GET();
        } else {
            b.POST(HttpRequest.BodyPublishers.ofString(corpo == null ? "{}" : corpo.toString(), StandardCharsets.UTF_8));
        }
        return httpClient.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private RespostaTef lerResposta(String json) throws Exception {
        JsonNode n = mapper.readTree(json);
        RespostaTef.Resultado resultado;
        try {
            resultado = RespostaTef.Resultado.valueOf(n.path("resultado").asText("ERRO"));
        } catch (IllegalArgumentException ex) {
            resultado = RespostaTef.Resultado.ERRO;
        }
        return new RespostaTef(resultado, texto(n, "nsu"), texto(n, "nsuHost"), texto(n, "autorizacao"), texto(n, "bandeira"),
                texto(n, "rede"), texto(n, "codigoRetorno"), texto(n, "mensagem"), texto(n, "comprovanteLoja"),
                texto(n, "comprovanteCliente"));
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        return v.isMissingNode() || v.isNull() ? null : v.asText();
    }

    private String urlBase() {
        if (urlFixa != null && !urlFixa.isBlank()) {
            return urlFixa;
        }
        PdvCaixa caixa = sessaoPdv.getCaixaAtual();
        if (caixa != null) {
            return configuracaoRepository.findFirstByCaixaId(caixa.getId()).map(PdvConfiguracao::getTefHiperlinkUrl)
                    .filter(u -> !u.isBlank()).orElse(null);
        }
        return configuracaoRepository.findAll().stream().map(PdvConfiguracao::getTefHiperlinkUrl)
                .filter(u -> u != null && !u.isBlank()).findFirst().orElse(null);
    }
}
