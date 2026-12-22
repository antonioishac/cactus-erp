package br.com.cactusdigital.erp.loja.config;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.loja.entity.PapelUsuarioLoja;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PoliticaPapelLojaTest {

    private static final Set<PapelUsuarioLoja> SO_ADM = Set.of(PapelUsuarioLoja.ADMINISTRADOR);

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/lojas/5/tema",
            "/api/v1/lojas/5/%74ema",
            "/api/v1/lojas/5//tema",
            "//api/v1/lojas/5/tema",
            "/api/v1/lojas/5/tema/",
            "/api/v1/lojas/5/tema;jsessionid=abc",
            "/api/v1/lojas/5;x=y/tema",
            "/api/v1/lojas/5/./tema",
            "/api/v1/lojas/5/x/../tema",
            "/api/v1/lojas/5/x/%2e%2e/tema",
            "/api/v1/lojas/5/%2e/tema",
            "/api/v1/%6Cojas/5/tema"})
    void grafiasAlternativasCaemNaMesmaRegra(String caminho) {
        assertThat(PoliticaPapelLoja.permitidos("PUT", caminho)).isEqualTo(SO_ADM);
    }

    @Test
    void reembolsoEErpComCodificacaoContinuamSoParaAdministrador() {
        assertThat(PoliticaPapelLoja.permitidos("POST", "/api/v1/pagamentos/9/%72eembolso")).isEqualTo(SO_ADM);
        assertThat(PoliticaPapelLoja.permitidos("PUT", "/api/v1/lojas/5/%65rp/sincronizar")).isEqualTo(SO_ADM);
    }

    @Test
    void caminhoSemRegraSegueSemRestricaoELeituraLivre() {
        assertThat(PoliticaPapelLoja.permitidos("GET", "/api/v1/lojas/5/tema")).isNull();
        assertThat(PoliticaPapelLoja.permitidos("GET", "/vitrine/x")).isNull();
        org.assertj.core.api.Assertions.assertThatCode(() -> PoliticaPapelLoja.permitidos("PUT", "/api/v1/lojas/5/%74ema%")).doesNotThrowAnyException(); // codificação inválida não derruba
    }
}
