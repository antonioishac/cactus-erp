package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.sefaz.IbsCbsProperties;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/** Rejeição de combinações inválidas e dos CST sem fonte de dado, com os motivos que o usuário vê no 422. */
class RegrasEmissaoIbsCbsTest {

    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final RegrasEmissaoIbsCbs desligado = new RegrasEmissaoIbsCbs(new IbsCbsProperties(false, null, null));
    private final RegrasEmissaoIbsCbs ligadoSemParametros = new RegrasEmissaoIbsCbs(new IbsCbsProperties(true, null, null));
    private final RegrasEmissaoIbsCbs ligadoCompleto = new RegrasEmissaoIbsCbs(new IbsCbsProperties(true, new BigDecimal("100"), "000001"));

    @Test
    void grupoPadraoSempreEmitido() {
        assertThat(desligado.motivoRecusa(c("000001", "000", true, false, false, true))).isEmpty();
        assertThat(desligado.motivoRecusa(c("200003", "200", true, true, false, true))).isEmpty();
        assertThat(desligado.motivoRecusa(c("410001", "410", false, false, false, true))).isEmpty();
    }

    @Test
    void cstEmDesacordoComOCClassTribEhRecusado() {
        assertThat(desligado.motivoRecusa(c("200003", "000", true, false, false, true)).orElseThrow())
                .contains("não corresponde", "200003");
    }

    @Test
    void classificacaoQueATabelaNaoAceitaEmNfeEhRecusada() {
        assertThat(desligado.motivoRecusa(c("000002", "000", true, false, false, false)).orElseThrow()).contains("não aceita", "NF-e");
    }

    @Test
    void motivoDoCadastroPrevalece() {
        ClassificacaoIbsCbsDTO c = new ClassificacaoIbsCbsDTO("000001", "000", true, false, ZERO, ZERO, "motivo do cadastro", false, true);
        assertThat(desligado.motivoRecusa(c)).contains("motivo do cadastro");
    }

    @Test
    void diferimentoExigeFlagEPercentual() {
        ClassificacaoIbsCbsDTO dif = c("510001", "510", true, false, false, true);
        assertThat(desligado.motivoRecusa(dif).orElseThrow()).contains("510", "cst-estendidos-habilitado");
        assertThat(ligadoSemParametros.motivoRecusa(dif).orElseThrow()).contains("percentual-diferimento", "pDif");
        assertThat(ligadoCompleto.motivoRecusa(dif)).isEmpty();
        assertThat(ligadoCompleto.motivoRecusa(c("515001", "515", true, true, false, true))).isEmpty();
        assertThat(new RegrasEmissaoIbsCbs(new IbsCbsProperties(true, new BigDecimal("101"), null)).motivoRecusa(dif)).isPresent();
        assertThat(new RegrasEmissaoIbsCbs(new IbsCbsProperties(true, ZERO, null)).motivoRecusa(dif)).isPresent();
    }

    @Test
    void tributacaoRegularExigeFlagEClassificacaoRegular() {
        ClassificacaoIbsCbsDTO suspensao = c("550001", "550", true, false, true, true);
        ClassificacaoIbsCbsDTO zonaFranca = c("200022", "200", true, true, true, true);
        assertThat(desligado.motivoRecusa(suspensao).orElseThrow()).contains("gTribRegular", "cst-estendidos-habilitado");
        assertThat(ligadoSemParametros.motivoRecusa(suspensao).orElseThrow()).contains("classificacao-regular");
        assertThat(ligadoSemParametros.motivoRecusa(zonaFranca).orElseThrow()).contains("classificacao-regular");
        assertThat(ligadoCompleto.motivoRecusa(suspensao)).isEmpty();
        assertThat(ligadoCompleto.motivoRecusa(zonaFranca)).isEmpty();
        assertThat(ligadoCompleto.codigoClassificacaoRegular()).isEqualTo("000001");
        assertThat(desligado.codigoClassificacaoRegular()).isNull();
    }

    @Test
    void suspensaoSemIndicadorDeTributacaoRegularNaoPassaComoCstPadrao() {
        // 550 sem ind_gTribRegular não existe na tabela; se aparecer, não é um CST que o grupo padrão cubra
        assertThat(ligadoCompleto.motivoRecusa(c("550001", "550", true, false, false, true))).isPresent();
    }

    @Test
    void cstSemFonteDeDadoSaoRecusadosMesmoComTudoLigado() {
        assertThat(ligadoCompleto.motivoRecusa(c("620001", "620", false, false, false, true)).orElseThrow()).contains("monofásica", "gIBSCBSMono");
        assertThat(ligadoCompleto.motivoRecusa(c("800001", "800", false, false, false, true)).orElseThrow()).contains("gTransfCred");
        assertThat(ligadoCompleto.motivoRecusa(c("810001", "810", false, false, false, true)).orElseThrow()).contains("gCredPresIBSZFM");
        assertThat(ligadoCompleto.motivoRecusa(c("811001", "811", false, false, false, true)).orElseThrow()).contains("gAjusteCompet");
        assertThat(ligadoCompleto.motivoRecusa(c("820001", "820", false, false, false, true)).orElseThrow()).contains("documento específico");
        assertThat(ligadoCompleto.motivoRecusa(c("830001", "830", true, false, false, true)).orElseThrow()).contains("exclusão da base");
        assertThat(ligadoCompleto.motivoRecusa(c("220001", "220", true, false, false, true)).orElseThrow()).contains("alíquota fixa");
        assertThat(ligadoCompleto.motivoRecusa(c("222001", "222", true, false, false, true)).orElseThrow()).contains("222");
    }

    @Test
    void classificacaoRegularPrecisaSerTributacaoComAliquota() {
        assertThat(ligadoCompleto.motivoRecusaRegular(c("000001", "000", true, false, false, true))).isEmpty();
        assertThat(ligadoCompleto.motivoRecusaRegular(c("200028", "200", true, true, false, true))).isEmpty();
        assertThat(ligadoCompleto.motivoRecusaRegular(c("550001", "550", true, false, true, true)).orElseThrow()).contains("classificação regular 550001");
        assertThat(ligadoCompleto.motivoRecusaRegular(c("510001", "510", true, false, false, true))).isPresent();
        assertThat(ligadoCompleto.motivoRecusaRegular(c("410001", "410", false, false, false, true))).isPresent();
        assertThat(ligadoCompleto.motivoRecusaRegular(c("000002", "000", true, false, false, false)).orElseThrow()).contains("não aceita");
    }

    private static ClassificacaoIbsCbsDTO c(String codigo, String cst, boolean exigeGrupo, boolean reducao, boolean regular, boolean aceitaNfe) {
        return new ClassificacaoIbsCbsDTO(codigo, cst, exigeGrupo, reducao, reducao ? new BigDecimal("60") : ZERO,
                reducao ? new BigDecimal("60") : ZERO, null, regular, aceitaNfe);
    }
}
