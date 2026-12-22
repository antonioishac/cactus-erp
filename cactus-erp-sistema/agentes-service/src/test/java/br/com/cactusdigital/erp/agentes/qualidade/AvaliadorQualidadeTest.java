package br.com.cactusdigital.erp.agentes.qualidade;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoQualidade;
import br.com.cactusdigital.erp.agentes.cliente.ReferenciaCadastro;
import br.com.cactusdigital.erp.agentes.qualidade.Achado.Pendencia;
import br.com.cactusdigital.erp.agentes.qualidade.ProblemaQualidade.Campo;
import java.util.List;
import org.junit.jupiter.api.Test;

class AvaliadorQualidadeTest {

    private static final Referencias REFS = new Referencias(
            List.of(new ReferenciaCadastro(1L, null, "UN", null), new ReferenciaCadastro(2L, null, "KG", null)),
            List.of(new ReferenciaCadastro(10L, "Melitta", null, null), new ReferenciaCadastro(11L, "SEM MARCA", null, null)),
            List.of(new ReferenciaCadastro(20L, "Refrigerante", null, null), new ReferenciaCadastro(21L, "Geral", null, null)));

    /** Produto sem nenhum problema; os testes trocam só o campo que querem estragar. */
    private static ProdutoQualidade ok(String nome, String gtin, String ncm, String unidade) {
        return new ProdutoQualidade(1L, nome, gtin, "C1", ncm, 1L, unidade, 10L, "Melitta", 20L, "Bebidas", null);
    }

    private static ProdutoQualidade completo() {
        return ok("Café Melitta 500g", "7891000100103", "09012100", "UN");
    }

    private static List<ProblemaQualidade> tipos(ProdutoQualidade p) {
        return AvaliadorQualidade.avaliar(p, REFS).stream().map(Achado::tipo).toList();
    }

    @Test
    void produtoSemProblemaNaoGeraNada() {
        assertThat(AvaliadorQualidade.avaliar(completo(), REFS)).isEmpty();
    }

    @Test
    void ncmComPontuacaoOuZeroPerdidoTemCorrecaoPendenteDaTabela() {
        Achado pontuado = AvaliadorQualidade.ncm(ok("X", null, "0901.21.00", "UN")).orElseThrow();
        assertThat(pontuado.valorSugerido()).isEqualTo("09012100");
        assertThat(pontuado.pendencia()).isEqualTo(Pendencia.NCM_NA_TABELA);

        Achado semZero = AvaliadorQualidade.ncm(ok("X", null, "9012100", "UN")).orElseThrow();
        assertThat(semZero.valorSugerido()).isEqualTo("09012100");
    }

    @Test
    void ncmAusenteOuIrrecuperavelSoSinaliza() {
        Achado ausente = AvaliadorQualidade.ncm(ok("X", null, null, "UN")).orElseThrow();
        assertThat(ausente.valorSugerido()).isNull();
        assertThat(ausente.campo()).isEqualTo(Campo.NCM);
        assertThat(AvaliadorQualidade.ncm(ok("X", null, "1234", "UN"))).get().extracting(Achado::valorSugerido).isNull();
    }

    @Test
    void gtinInvalidoSugereLimpezaDeSeparadoresOuSoSinalizaComODigitoEsperado() {
        Achado separador = AvaliadorQualidade.gtin(ok("X", "789 1000 100103", "09012100", "UN")).orElseThrow();
        assertThat(separador.valorSugerido()).isEqualTo("7891000100103");

        Achado digito = AvaliadorQualidade.gtin(ok("X", "7891000100104", "09012100", "UN")).orElseThrow();
        assertThat(digito.valorSugerido()).isNull();
        assertThat(digito.justificativa()).contains("esperado 3");

        assertThat(AvaliadorQualidade.gtin(ok("X", "", "09012100", "UN"))).isEmpty();
        assertThat(AvaliadorQualidade.gtin(ok("X", null, "09012100", "UN"))).isEmpty();
    }

    @Test
    void descricaoForaDoPadraoSugereOTextoAjustadoPelaRegra() {
        Achado a = AvaliadorQualidade.descricao(ok("CAFE  MELITTA 500G", null, "09012100", "UN")).orElseThrow();
        assertThat(a.valorSugerido()).isEqualTo("Cafe Melitta 500g");
        assertThat(a.pendencia()).isEqualTo(Pendencia.NENHUMA);
    }

    @Test
    void descricaoIlegivelFicaPendenteDoModelo() {
        Achado a = AvaliadorQualidade.descricao(ok("Prsc Fat Kg", null, "09012100", "UN")).orElseThrow();
        assertThat(a.valorSugerido()).isNull();
        assertThat(a.pendencia()).isEqualTo(Pendencia.DESCRICAO);
    }

    @Test
    void unidadeIncoerenteComONome() {
        Achado granel = AvaliadorQualidade.unidade(ok("Banana Prata Kg", null, "08039000", "UN"), REFS).orElseThrow();
        assertThat(granel.valorSugerido()).isEqualTo("KG");
        assertThat(granel.idSugerido()).isEqualTo(2L);

        Achado embalado = AvaliadorQualidade.unidade(ok("Arroz Tipo 1 5kg", null, "10063021", "KG"), REFS).orElseThrow();
        assertThat(embalado.valorSugerido()).isEqualTo("UN");
        assertThat(embalado.idSugerido()).isEqualTo(1L);

        assertThat(AvaliadorQualidade.unidade(ok("Arroz Tipo 1 5kg", null, "10063021", "UN"), REFS)).isEmpty();
        assertThat(AvaliadorQualidade.unidade(new ProdutoQualidade(1L, "Queijo Fatiado 200g", null, "C", "04061010", 2L, "KG", 10L, "M", 20L, "B", 1234), REFS)).isEmpty();
    }

    @Test
    void unidadeSemDestinoNoCadastroSoSinaliza() {
        Achado a = AvaliadorQualidade.unidade(ok("Banana Kg", null, "08039000", "UN"), Referencias.vazias()).orElseThrow();
        assertThat(a.valorSugerido()).isNull();
    }

    @Test
    void semMarcaOuCategoriaResolvePeloNomeSenaoPedeOModelo() {
        ProdutoQualidade semMarca = new ProdutoQualidade(1L, "Café Melitta Tradicional", null, "C", "09012100", 1L, "UN", null, null, 20L, "Bebidas", null);
        Achado marca = AvaliadorQualidade.marca(semMarca, REFS).orElseThrow();
        assertThat(marca.valorSugerido()).isEqualTo("Melitta");
        assertThat(marca.idSugerido()).isEqualTo(10L);

        ProdutoQualidade semNada = new ProdutoQualidade(1L, "Produto Estranho", null, "C", "09012100", 1L, "UN", 11L, "SEM MARCA", 21L, "Geral", null);
        assertThat(AvaliadorQualidade.marca(semNada, REFS).orElseThrow().pendencia()).isEqualTo(Pendencia.MARCA);
        assertThat(AvaliadorQualidade.categoria(semNada, REFS).orElseThrow().pendencia()).isEqualTo(Pendencia.CATEGORIA);

        ProdutoQualidade refri = new ProdutoQualidade(1L, "Refrigerante Cola 2L", null, "C", "22021000", 1L, "UN", 10L, "Melitta", null, null, null);
        Achado categoria = AvaliadorQualidade.categoria(refri, REFS).orElseThrow();
        assertThat(categoria.valorSugerido()).isEqualTo("Refrigerante");
        assertThat(categoria.idSugerido()).isEqualTo(20L);
    }

    @Test
    void produtoComVariosProblemasGeraUmAchadoPorProblema() {
        ProdutoQualidade p = new ProdutoQualidade(1L, "CAFE 500G", "7891000100104", "C", "0901", 1L, "UN", null, null, null, null, null);

        assertThat(tipos(p)).containsExactlyInAnyOrder(ProblemaQualidade.NCM_INVALIDO, ProblemaQualidade.GTIN_INVALIDO,
                ProblemaQualidade.DESCRICAO_FORA_PADRAO, ProblemaQualidade.SEM_CATEGORIA, ProblemaQualidade.SEM_MARCA);
    }
}
