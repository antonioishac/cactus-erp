package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.fiscal.dto.OrientacaoSefaz;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Catálogo de cStat: cenários HML-NFE-02/03/05 e a regra de não inventar descrição oficial. */
class CatalogoRejeicoesSefazTest {

    @ParameterizedTest
    @ValueSource(strings = {"100", "101", "102", "110", "151", "155", "204", "205", "206", "207", "208", "209", "210", "213", "215",
            "225", "226", "228", "229", "230", "233", "234", "235", "236", "238", "239", "242", "246", "253", "254", "255", "256",
            "257", "258", "259", "260", "261"})
    void codigosPedidosEstaoNoCatalogoComMensagemEAcao(String codigo) {
        OrientacaoSefaz o = CatalogoRejeicoesSefaz.buscar(codigo);

        assertThat(o).isNotNull();
        assertThat(o.codigo()).isEqualTo(codigo);
        assertThat(o.categoria()).isIn(CatalogoRejeicoesSefaz.SUCESSO, CatalogoRejeicoesSefaz.CORRIGIR_DADOS,
                CatalogoRejeicoesSefaz.AGUARDAR, CatalogoRejeicoesSefaz.CONTINGENCIA, CatalogoRejeicoesSefaz.DEFINITIVA);
        assertThat(o.mensagemAmigavel()).isNotBlank();
        assertThat(o.acaoSugerida()).isNotBlank();
    }

    @Test
    void rejeicaoDeIeOrientaCorrigirCadastro() { // HML-NFE-02
        OrientacaoSefaz o = CatalogoRejeicoesSefaz.orientar("209");

        assertThat(o.categoria()).isEqualTo(CatalogoRejeicoesSefaz.CORRIGIR_DADOS);
        assertThat(o.reprocessavel()).isTrue();
        assertThat(o.descricaoOficial()).isEqualTo("IE do emitente inválida");
    }

    @Test
    void duplicidade204OrientaConsultarPelaChave() { // HML-NFE-03
        OrientacaoSefaz o = CatalogoRejeicoesSefaz.orientar("204");

        assertThat(o.acaoSugerida()).contains("consulte a nota pela chave");
        assertThat(o.reprocessavel()).isTrue();
    }

    @Test
    void cancelamentoForaDoPrazoOrientaAlternativa() { // HML-NFE-05
        assertThat(CatalogoRejeicoesSefaz.orientar("155").acaoSugerida()).contains("devolução").contains("NF complementar");
    }

    @Test
    void usoDenegadoEDefinitivo() {
        assertThat(CatalogoRejeicoesSefaz.orientar("110").categoria()).isEqualTo(CatalogoRejeicoesSefaz.DEFINITIVA);
        assertThat(CatalogoRejeicoesSefaz.orientar("110").reprocessavel()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"246", "260", "261"})
    void codigoSemTextoOficialSeguroNaoTemDescricaoInventada(String codigo) {
        assertThat(CatalogoRejeicoesSefaz.orientar(codigo).descricaoOficial()).isNull();
    }

    @Test
    void codigoForaDoCatalogoRecebeOrientacaoGenericaPelaFaixa() {
        assertThat(CatalogoRejeicoesSefaz.orientar("598").categoria()).isEqualTo(CatalogoRejeicoesSefaz.CORRIGIR_DADOS);
        assertThat(CatalogoRejeicoesSefaz.orientar("598").descricaoOficial()).isNull();
        assertThat(CatalogoRejeicoesSefaz.orientar("303").categoria()).isEqualTo(CatalogoRejeicoesSefaz.DEFINITIVA);
    }

    @Test
    void semCodigoNaoHaOrientacao() {
        assertThat(CatalogoRejeicoesSefaz.orientar(null)).isNull();
        assertThat(CatalogoRejeicoesSefaz.orientar(" ")).isNull();
    }

    @Test
    void listaNaoTemCodigoRepetido() {
        List<String> codigos = CatalogoRejeicoesSefaz.todos().stream().map(OrientacaoSefaz::codigo).toList();
        assertThat(codigos).doesNotHaveDuplicates();
    }
}
