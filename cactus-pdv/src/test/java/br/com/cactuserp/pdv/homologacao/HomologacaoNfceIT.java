package br.com.cactuserp.pdv.homologacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.PdvApplication;
import br.com.cactuserp.pdv.config.SessaoPdv;
import br.com.cactuserp.pdv.entity.*;
import br.com.cactuserp.pdv.repository.*;
import br.com.cactuserp.pdv.service.*;
import br.com.cactuserp.pdv.service.fiscal.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.nfe.NFTipoEmissao;
import com.fincatto.documentofiscal.nfe.NFeConfig;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNota;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * NFC-e de HOMOLOGAÇÃO pelo fluxo real do PDV, sem tela: venda, autorizar, DANFE, cancelar e inutilizar.
 * Rodar por {@code tools/homologacao/testar-nfce-pdv.ps1}, que pede a senha do certificado e passa os dados por
 * variável de ambiente. Só o schema {@code cactus_pdv_e2e}; produção travada por propriedade de teste.
 * Com {@code CACTUS_HML_SIMULAR=1} nada é transmitido (a SEFAZ é simulada).
 */
@EnabledIfEnvironmentVariable(named = "CACTUS_HML_NFCE", matches = "1")
@SpringBootTest(classes = PdvApplication.class, properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/cactus_pdv_e2e",
        "spring.datasource.username=root",
        "spring.datasource.password=${DB_PASSWORD}",
        "spring.datasource.hikari.maximum-pool-size=3",
        "cactus.pdv.sync.habilitado=false",
        "cactus.pdv.fiscal.permitir-producao=false",
        "cactus.pdv.fiscal.timeout-ms=30000",
        "logging.level.root=WARN"})
class HomologacaoNfceIT {

    private static final boolean SIMULAR = "1".equals(System.getenv("CACTUS_HML_SIMULAR"));
    private static final ZoneId BRASILIA = ZoneId.of("America/Sao_Paulo");
    private static final long PRODUTO_ERP = 9700001L;
    private static final String JUSTIFICATIVA = "Teste de homologacao do PDV sem valor fiscal";

    @TestConfiguration
    static class Transmissao {
        @Bean
        @Primary
        TransmissorNfce transmissorHomologacao(SefazTransmissorNfce real) {
            return SIMULAR ? new Simulado() : real;
        }
    }

    // jobs agendados fora: só este teste fala com a SEFAZ
    @MockitoBean ReprocessamentoFiscalService reprocessamento;
    @MockitoBean RegularizacaoNumeracaoNfceService regularizacao;

    @Autowired VendaService vendaService;
    @Autowired EmissaoFiscalService emissao;
    @Autowired CancelamentoVendaService cancelamento;
    @Autowired PdvMovimentoService movimentoService;
    @Autowired FechamentoMovimentoService fechamentoService;
    @Autowired ImportadorCadastroErp importador;
    @Autowired SessaoPdv sessao;
    @Autowired JdbcTemplate jdbc;
    @Autowired PdvCaixaRepository caixaRepo;
    @Autowired PdvOperadorRepository operadorRepo;
    @Autowired ProdutoRepository produtoRepo;
    @Autowired TipoPagamentoRepository formaRepo;
    @Autowired PdvVendaCabecalhoRepository cabecalhoRepo;
    @Autowired PdvNfceXmlRepository xmlRepo;
    @Autowired LojaConfiguracaoRepository lojaRepo;
    @Autowired TransmissorNfce transmissor;
    @Autowired NfceConfigFactory configFactory;
    @Autowired CertificadosNfceProvider certificados;
    @Autowired FiscalPdvProperties propriedades;

    private Path evidencias;
    private Path privado;

    @Test
    void vendaAutorizarCancelarInutilizar() throws Exception {
        preparaPastas();
        assertThat(env("CACTUS_HML_TP_AMB", "2")).as("só homologação").isEqualTo("2");
        assertThat(propriedades.permitirProducao()).as("produção travada").isFalse();
        var certificado = certificados.certificado();
        if (!SIMULAR) {
            String titular = certificado.x509().getSubjectX500Principal().getName().replaceAll("\\D", "");
            assertThat(titular.contains(env("CACTUS_HML_CNPJ", "?").substring(0, 8)))
                    .as("o CNPJ do certificado precisa ter a mesma raiz do CNPJ do seed.env (a SEFAZ rejeitaria)").isTrue();
        }

        configurarLoja();
        LojaConfiguracao loja = lojaRepo.buscarConfiguracao().orElseThrow();
        NFeConfig config = configFactory.paraTransmissao(loja, false, NFTipoEmissao.EMISSAO_NORMAL);
        assertThat(config.getAmbiente()).isEqualTo(DFAmbiente.HOMOLOGACAO);

        if (!SIMULAR) {
            boolean ativo;
            try {
                ativo = transmissor.servicoEmOperacao(config);
            } catch (RuntimeException e) {
                registrar("status-servico", "FALHA", "motivo", e.getMessage());
                throw e;
            }
            registrar("status-servico", ativo ? "OK" : "FALHA");
            assertThat(ativo).as("SEFAZ de homologação em operação").isTrue();
        }

        int serie = Integer.parseInt(env("CACTUS_HML_SERIE_PDV", "2"));
        // segundos desde 2026: não repete número entre execuções nem depois de recriar o schema de teste
        long numero = ChronoUnit.SECONDS.between(LocalDateTime.of(2026, 1, 1, 0, 0), LocalDateTime.now(BRASILIA));
        PdvCaixa caixa = caixaHomologacao(serie, numero);
        PdvOperador operador = operador("hml.caixa", "O");
        PdvOperador gerente = operador("hml.gerente", "G");
        jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO='F' WHERE (ID_PDV_CAIXA=? OR ID_PDV_OPERADOR IN (?,?)) "
                + "AND STATUS_MOVIMENTO<>'F'", caixa.getId(), operador.getId(), gerente.getId());
        PdvMovimento movimento = movimentoService.abrirMovimento(operador, caixa, gerente, BigDecimal.ZERO, "PDV-HML");
        sessao.iniciarSessao(movimento);
        try {
            Produto produto = produto(loja.getCrt());
            TipoPagamento dinheiro = dinheiro();

            // venda
            PdvVendaCabecalho cupom = vendaService.abrirCupomSeNaoExistir(movimento);
            vendaService.adicionarItem(cupom, produto, BigDecimal.ONE);
            cupom = vendaService.buscarCupomAberto(movimento).orElseThrow();
            cupom = vendaService.finalizarVenda(cupom,
                    List.of(new VendaService.PagamentoLancado(dinheiro, cupom.getValorTotalDocumento())));
            registrar("venda", "OK");

            // autorizar
            var resultado = emissao.emitir(caixa, cupom);
            PdvVendaCabecalho emitido = cabecalhoRepo.findById(cupom.getId()).orElseThrow();
            boolean autorizada = StatusFiscal.AUTORIZADA.equals(emitido.getStatusFiscal());
            registrar("autorizar", autorizada ? "OK" : "FALHA", "statusFiscal", emitido.getStatusFiscal(),
                    "cStat", emitido.getCodigoStatusSefaz(), "motivo", emitido.getMensagemFiscal(),
                    "chave", mascarar(emitido.getChaveAcessoFiscal()), "protocolo", mascarar(emitido.getProtocoloAutorizacao()),
                    "serie", serie, "numero", emitido.getNfceNumero());
            PdvNfceXml xml = xmlRepo.findById(cupom.getId()).orElse(null);
            if (xml != null) {
                gravar("nfce-assinada.xml", xml.getXmlLoteAssinado());
                assertThat(xml.getXmlLoteAssinado()).contains("<tpAmb>2</tpAmb>").doesNotContain("<tpAmb>1</tpAmb>");
            }
            assertThat(autorizada).as("NFC-e autorizada: " + limpar(resultado.toString())).isTrue();

            // DANFE a partir do nfeProc autorizado
            gravar("nfce-autorizada.xml", xml.getXmlProcessado());
            danfe(xml.getXmlProcessado());
            registrar("danfe", "OK");

            // cancelar (a venda e a NFC-e, como no PDV)
            pausa();
            try {
                PdvVendaCabecalho cancelada = cancelamento.cancelar(emitido, JUSTIFICATIVA, operador, gerente);
                assertThat(cancelada.getStatusVenda()).isEqualTo(StatusVenda.C);
                registrar("cancelar", "OK", "cStat", cancelada.getCodigoStatusSefaz(),
                        "protocolo", mascarar(cancelada.getProtocoloCancelamento()));
                xmlRepo.findById(cupom.getId()).ifPresent(x -> gravar("nfce-cancelamento.xml", x.getXmlCancelamento()));
            } catch (RuntimeException e) {
                registrar("cancelar", "FALHA", "motivo", e.getMessage());
                throw e;
            }

            // inutilizar o número seguinte, que nunca foi usado
            pausa();
            jdbc.update("UPDATE PDV_CONFIGURACAO SET NFCE_PROXIMO_NUMERO = NFCE_PROXIMO_NUMERO + 1 WHERE ID_PDV_CAIXA = ?", caixa.getId());
            long pulado = emitido.getNfceNumero() + 1;
            var evento = transmissor.inutilizar(LocalDate.now(BRASILIA).getYear() % 100, loja.getCnpj(), serie, pulado,
                    JUSTIFICATIVA, config);
            // Ajuste SINIEF 38/2026: SP, BA e AC não têm inutilização; o PDV só registra o salto nessas UFs
            boolean dispensada = List.of("SP", "BA", "AC").contains(loja.getUf());
            registrar("inutilizar", evento.homologado() ? "OK" : dispensada ? "NAO_SE_APLICA_NA_UF" : "FALHA",
                    "cStat", evento.codigoStatus(), "motivo", evento.motivo(), "protocolo", mascarar(evento.protocolo()),
                    "numero", pulado);
            if (evento.homologado()) {
                gravar("nfce-inutilizacao.xml", evento.xml());
            }
            assertThat(evento.homologado() || dispensada).as("inutilização: " + evento.codigoStatus()).isTrue();
        } finally {
            try {
                fechamentoService.fecharMovimento(movimento, movimento.getValorFundoInicial(), gerente);
            } catch (RuntimeException e) {
                jdbc.update("UPDATE PDV_MOVIMENTO SET STATUS_MOVIMENTO='F' WHERE ID=?", movimento.getId());
            }
            sessao.limparCupom();
            sessao.encerrarSessao();
        }
    }

    // ---------------------------------------------------------------- dados de teste

    private void configurarLoja() {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM LOJA_CONFIGURACAO", Integer.class) == 0) {
            jdbc.update("INSERT INTO LOJA_CONFIGURACAO () VALUES ()");
        }
        String ibge = env("CACTUS_HML_MUNICIPIO_IBGE", null);
        jdbc.update("UPDATE LOJA_CONFIGURACAO SET CNPJ=?, INSCRICAO_ESTADUAL=?, RAZAO_SOCIAL=?, NOME_FANTASIA=?, CRT=?, "
                        + "LOGRADOURO=?, NUMERO=?, COMPLEMENTO=NULL, BAIRRO=?, CEP=?, CODIGO_IBGE_CIDADE=?, CIDADE=?, "
                        + "CODIGO_IBGE_UF=?, UF=?, TELEFONE=NULL",
                env("CACTUS_HML_CNPJ", null), env("CACTUS_HML_IE", null), env("CACTUS_HML_RAZAO_SOCIAL", null),
                env("CACTUS_HML_NOME_FANTASIA", ""), env("CACTUS_HML_CRT", null), env("CACTUS_HML_LOGRADOURO", null),
                env("CACTUS_HML_NUMERO", "S/N"), env("CACTUS_HML_BAIRRO", null), env("CACTUS_HML_CEP", null),
                Long.parseLong(ibge), env("CACTUS_HML_MUNICIPIO", null), Long.parseLong(ibge.substring(0, 2)),
                env("CACTUS_HML_UF", null).toUpperCase());
    }

    private PdvCaixa caixaHomologacao(int serie, long numero) {
        String nome = "CAIXA HML NFCE";
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PDV_CAIXA WHERE NOME=?", Integer.class, nome) == 0) {
            jdbc.update("INSERT INTO PDV_CAIXA (NOME, DATA_CADASTRO) VALUES (?, CURDATE())", nome);
        }
        Long id = jdbc.queryForObject("SELECT MIN(ID) FROM PDV_CAIXA WHERE NOME=?", Long.class, nome);
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PDV_CONFIGURACAO WHERE ID_PDV_CAIXA=?", Integer.class, id) == 0) {
            jdbc.update("INSERT INTO PDV_CONFIGURACAO (ID_PDV_CAIXA) VALUES (?)", id);
        }
        jdbc.update("UPDATE PDV_CONFIGURACAO SET NFCE_HABILITADA='S', NFCE_AMBIENTE='2', NFCE_SERIE=?, NFCE_PROXIMO_NUMERO=? "
                + "WHERE ID_PDV_CAIXA=?", serie, numero, id);
        return caixaRepo.findById(id).orElseThrow();
    }

    private PdvOperador operador(String login, String nivel) {
        return operadorRepo.findByLogin(login).orElseGet(() -> {
            jdbc.update("INSERT INTO COLABORADOR (NOME, NIVEL_AUTORIZACAO) VALUES (?, ?)", login, nivel);
            jdbc.update("INSERT INTO PDV_OPERADOR (ID_COLABORADOR, LOGIN, SENHA) VALUES (LAST_INSERT_ID(), ?, 'x')", login);
            return operadorRepo.findByLogin(login).orElseThrow();
        });
    }

    private Produto produto(String crt) throws Exception {
        if (jdbc.queryForObject("SELECT COUNT(*) FROM PRODUTO WHERE ID_ERP=?", Integer.class, PRODUTO_ERP) == 0) {
            jdbc.update("INSERT INTO PRODUTO_TIPO (DESCRICAO) SELECT 'TIPO IT' FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM PRODUTO_TIPO)");
            jdbc.update("INSERT INTO TRIBUT_GRUPO_TRIBUTARIO (DESCRICAO) SELECT 'GRUPO IT' FROM DUAL "
                    + "WHERE NOT EXISTS (SELECT 1 FROM TRIBUT_GRUPO_TRIBUTARIO)");
            importador.importarProduto(new ObjectMapper().readTree("{\"id\": " + PRODUTO_ERP + ", \"nome\": \"PRODUTO TESTE HML\", "
                    + "\"descricaoPdv\": \"PRODUTO TESTE HML\", \"produtoUnidadeSigla\": \"UN\", \"valorVenda\": 1.00, "
                    + "\"quantidadeEstoque\": 100000, \"situacao\": \"ATIVO\"}"));
        }
        boolean normal = "3".equals(crt);
        jdbc.update("UPDATE PRODUTO SET CODIGO_NCM='19059090', CSOSN=?, CST=?, TAXA_ICMS=0, TAXA_PIS=0, TAXA_COFINS=0, "
                + "QUANTIDADE_ESTOQUE=100000 WHERE ID_ERP=?", normal ? null : "102", normal ? "41" : null, PRODUTO_ERP);
        return produtoRepo.findById(jdbc.queryForObject("SELECT ID FROM PRODUTO WHERE ID_ERP=?", Long.class, PRODUTO_ERP)).orElseThrow();
    }

    private TipoPagamento dinheiro() {
        return formaRepo.findAll().stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseGet(() -> {
            jdbc.update("INSERT INTO PDV_TIPO_PAGAMENTO (CODIGO, DESCRICAO, PERMITE_TROCO, CODIGO_PAGAMENTO_NFCE) "
                    + "VALUES ('01', 'DINHEIRO', 'S', '01')");
            return formaRepo.findAll().stream().filter(TipoPagamento::ehDinheiro).findFirst().orElseThrow();
        });
    }

    // ---------------------------------------------------------------- evidências

    private void preparaPastas() throws IOException {
        Path base = Path.of(env("CACTUS_HML_EVIDENCIAS", null));
        String carimbo = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        privado = Files.createDirectories(base.resolve("privado").resolve("nfce-pdv-" + carimbo));
        evidencias = base.resolve("nfce-pdv-" + carimbo + ".jsonl");
        System.out.println("HML-EVIDENCIAS " + evidencias);
        System.out.println("HML-PRIVADO " + privado);
    }

    /** Uma linha por passo, sem dados do emitente; pares chave/valor. */
    private void registrar(String passo, String resultado, Object... pares) {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("data", LocalDateTime.now().withNano(0).toString());
        linha.put("modo", SIMULAR ? "SIMULADO (nada transmitido)" : "HOMOLOGACAO");
        linha.put("passo", passo);
        linha.put("resultado", resultado);
        for (int i = 0; i < pares.length; i += 2) {
            linha.put((String) pares[i], pares[i + 1] instanceof String s ? limpar(s) : pares[i + 1]);
        }
        try {
            Files.writeString(evidencias, new ObjectMapper().writeValueAsString(linha) + System.lineSeparator(),
                    StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void gravar(String nome, String conteudo) {
        if (conteudo == null) {
            return;
        }
        try {
            Files.writeString(privado.resolve(nome), conteudo, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private void danfe(String xml) throws Exception {
        List<DanfceCupom.Bloco> blocos = DanfceCupom.montar(xml, null);
        StringBuilder texto = new StringBuilder();
        int altura = 20;
        for (var b : blocos) {
            texto.append(b.tipo() == DanfceCupom.Tipo.QRCODE ? "[QR CODE] " + b.texto()
                    : b.alinhamento() == 1 ? " ".repeat(Math.max(0, (DanfceCupom.COLUNAS - b.texto().length()) / 2)) + b.texto()
                    : b.texto()).append('\n');
            altura += b.tipo() == DanfceCupom.Tipo.QRCODE ? 260 : 18;
        }
        gravar("danfe-nfce.txt", texto.toString());

        BufferedImage imagem = new BufferedImage(420, altura, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = imagem.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, imagem.getWidth(), altura);
        g.setColor(Color.BLACK);
        int y = 20;
        for (var b : blocos) {
            if (b.tipo() == DanfceCupom.Tipo.QRCODE) {
                BitMatrix qr = new QRCodeWriter().encode(b.texto(), BarcodeFormat.QR_CODE, 240, 240);
                for (int i = 0; i < 240; i++) {
                    for (int j = 0; j < 240; j++) {
                        if (qr.get(i, j)) {
                            imagem.setRGB(90 + i, y + j, 0);
                        }
                    }
                }
                y += 260;
            } else {
                g.setFont(new Font(Font.MONOSPACED, b.negrito() ? Font.BOLD : Font.PLAIN, 14));
                int x = b.alinhamento() == 1 ? (420 - g.getFontMetrics().stringWidth(b.texto())) / 2 : 30;
                g.drawString(b.texto(), x, y);
                y += 18;
            }
        }
        g.dispose();
        ImageIO.write(imagem, "png", privado.resolve("danfe-nfce.png").toFile());
    }

    private static String limpar(String texto) {
        if (texto == null) {
            return null;
        }
        for (String nome : List.of("RAZAO_SOCIAL", "NOME_FANTASIA", "CNPJ", "IE", "LOGRADOURO", "BAIRRO", "CEP")) {
            String valor = env("CACTUS_HML_" + nome, "");
            if (valor.length() >= 4) {
                texto = texto.replaceAll("(?i)" + java.util.regex.Pattern.quote(valor), "<" + nome + ">");
            }
        }
        return texto.replaceAll("(?i)[a-z]:[\\\\/][^,;)\\]\"]*", "<caminho>").replaceAll("\\d{11,}", "<numero>");
    }

    private static String mascarar(String numero) {
        return numero == null || numero.length() <= 4 ? numero : "..." + numero.substring(numero.length() - 4);
    }

    private static void pausa() throws InterruptedException {
        Thread.sleep(SIMULAR ? 0 : 5000);
    }

    private static String env(String nome, String padrao) {
        String valor = System.getenv(nome);
        if (valor != null && !valor.isBlank()) {
            return valor.strip();
        }
        if (padrao == null) {
            throw new IllegalStateException("Variável " + nome + " ausente (tools/homologacao/seed.env).");
        }
        return padrao;
    }

    /** SEFAZ de mentira para provar o roteiro sem transmitir. */
    private static final class Simulado implements TransmissorNfce {

        @Override
        public RetornoAutorizacao autorizar(String xmlLote, NFNota nota, NFeConfig config) {
            String proc = "<nfeProc xmlns=\"http://www.portalfiscal.inf.br/nfe\" versao=\"4.00\">" + nota
                    + "<protNFe versao=\"4.00\"><infProt><verAplic>SIMULADO</verAplic><dhRecbto>"
                    + ZonedDateTime.now(BRASILIA).truncatedTo(ChronoUnit.SECONDS).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                    + "</dhRecbto><nProt>135000000000001</nProt><cStat>100</cStat></infProt></protNFe></nfeProc>";
            return new RetornoAutorizacao(Resultado.AUTORIZADA, "100", "SIMULADO", "135000000000001", "SIMULADO", proc);
        }

        @Override
        public RetornoConsulta consultar(String chave, NFNota nota, NFeConfig config) {
            return new RetornoConsulta(SituacaoConsulta.NAO_ENCONTRADA, "217", "SIMULADO", null, null, null);
        }

        @Override
        public boolean servicoEmOperacao(NFeConfig config) {
            return true;
        }

        @Override
        public RetornoEvento cancelar(String chave, String protocolo, String justificativa, NFeConfig config) {
            return new RetornoEvento(true, "135", "SIMULADO", "135000000000002", "<procEventoNFe/>");
        }

        @Override
        public RetornoEvento cancelarPorSubstituicao(String chave, String protocolo, String justificativa, String versao,
                                                     String substituta, NFeConfig config) {
            return cancelar(chave, protocolo, justificativa, config);
        }

        @Override
        public RetornoEvento inutilizar(int ano, String cnpj, int serie, long numero, String justificativa, NFeConfig config) {
            return new RetornoEvento(true, "102", "SIMULADO", "135000000000003", "<retInutNFe/>");
        }
    }
}
