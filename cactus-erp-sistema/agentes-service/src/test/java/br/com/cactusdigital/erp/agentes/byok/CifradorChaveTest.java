package br.com.cactusdigital.erp.agentes.byok;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.agentes.config.ByokProperties;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class CifradorChaveTest {

    private static final String MESTRA = Base64.getEncoder().encodeToString(new byte[32]);
    private static final String OUTRA = Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes());

    private static CifradorChave com(String mestra, boolean prod) {
        return new CifradorChave(new ByokProperties(true, mestra, "", ""), prod);
    }

    @Test
    void cifraEDecifraEOTextoCifradoNaoContemAChave() {
        CifradorChave c = com(MESTRA, true);
        String cifrado = c.cifrar(7L, "sk-ant-segredo-1234");
        assertThat(cifrado).startsWith("v1:").doesNotContain("segredo");
        assertThat(c.decifrar(7L, cifrado)).isEqualTo("sk-ant-segredo-1234");
    }

    @Test
    void cadaCifragemUsaUmIvDiferente() {
        CifradorChave c = com(MESTRA, true);
        assertThat(c.cifrar(1L, "mesma-chave-123")).isNotEqualTo(c.cifrar(1L, "mesma-chave-123"));
    }

    @Test
    void registroCopiadoParaOutraEmpresaNaoAbre() {
        CifradorChave c = com(MESTRA, true);
        String cifrado = c.cifrar(1L, "chave-da-empresa-1");
        assertThatThrownBy(() -> c.decifrar(2L, cifrado)).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("chave-da-empresa-1");
    }

    @Test
    void chaveMestraTrocadaOuRegistroAdulteradoNaoAbre() {
        String cifrado = com(MESTRA, true).cifrar(1L, "chave-da-empresa-1");
        assertThatThrownBy(() -> com(OUTRA, true).decifrar(1L, cifrado)).isInstanceOf(IllegalStateException.class);
        String adulterado = cifrado.substring(0, cifrado.length() - 4) + "AAAA";
        assertThatThrownBy(() -> com(MESTRA, true).decifrar(1L, adulterado)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void emProdLigadoSemChaveMestraNaoSobe() {
        assertThatThrownBy(() -> com("", true)).isInstanceOf(IllegalStateException.class).hasMessageContaining("chave-mestra");
    }

    @Test
    void chaveMestraComTamanhoOuFormatoErradoNaoSobe() {
        assertThatThrownBy(() -> com(Base64.getEncoder().encodeToString(new byte[16]), true)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> com("não é base64!!", false)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void foraDeProdSemChaveMestraUsaChaveEfemera() {
        CifradorChave c = com("", false);
        assertThat(c.decifrar(1L, c.cifrar(1L, "chave-dev-123456"))).isEqualTo("chave-dev-123456");
    }

    @Test
    void desligadoNaoExigeChaveENaoCifra() {
        CifradorChave c = new CifradorChave(new ByokProperties(false, "", "", ""), true);
        assertThat(c.disponivel()).isFalse();
        assertThatThrownBy(() -> c.cifrar(1L, "x")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void propriedadesNaoImprimemAChaveMestra() {
        assertThat(new ByokProperties(true, MESTRA, "", "").toString()).doesNotContain(MESTRA);
    }
}
