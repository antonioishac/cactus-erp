package br.com.cactusdigital.erp.agentes.preco;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.config.PrecoMargemProperties;
import br.com.cactusdigital.erp.agentes.config.PrecoMargemProperties.Arredondamento;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Motivo;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Parado;
import br.com.cactusdigital.erp.agentes.preco.PrecificadorMargem.Produto;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class PrecificadorMargemTest {

    private static PrecoMargemProperties cfg(Arredondamento arred) {
        return new PrecoMargemProperties(new BigDecimal("0.15"), new BigDecimal("0.25"), new BigDecimal("0.05"), new BigDecimal("0.30"),
                new BigDecimal("0.10"), new BigDecimal("0.01"), arred, 60, 2000, 200, 10, 4000);
    }

    private static Produto produto(String custo, String compra, String preco) {
        return new Produto(1L, "Café 500g", custo == null ? null : new BigDecimal(custo), compra == null ? null : new BigDecimal(compra),
                preco == null ? null : new BigDecimal(preco));
    }

    @Test
    void margemSaudavelNaoGeraSugestao() {
        assertThat(PrecificadorMargem.avaliar(produto("8.00", "8.00", "12.00"), null, cfg(Arredondamento.NENHUM))).isEmpty();
    }

    @Test
    void semCustoOuSemPrecoNaoSugere() {
        assertThat(PrecificadorMargem.avaliar(produto(null, null, "12.00"), null, cfg(Arredondamento.NENHUM))).isEmpty();
        assertThat(PrecificadorMargem.avaliar(produto("0", "0", "12.00"), null, cfg(Arredondamento.NENHUM))).isEmpty();
        assertThat(PrecificadorMargem.avaliar(produto("8.00", null, null), null, cfg(Arredondamento.NENHUM))).isEmpty();
    }

    @Test
    void margemBaixaSugerePrecoNaMargemAlvo() {
        // custo 10, preço 11 → margem 9,1% < 15%. Alvo 25% → 13,33; arredondado para cima: 13,34 (sem psicológico)
        var s = PrecificadorMargem.avaliar(produto("10.00", null, "11.00"), null, cfg(Arredondamento.NENHUM)).orElseThrow();

        assertThat(s.motivo()).isEqualTo(Motivo.MARGEM_BAIXA);
        assertThat(s.precoSugerido()).isEqualByComparingTo("13.34");
        assertThat(s.margemSugerida()).isGreaterThanOrEqualTo(new BigDecimal("0.25"));
        assertThat(s.margemAtual()).isEqualByComparingTo("0.0909");
        assertThat(s.justificativa()).contains("9,1%").contains("R$ 13,34");
    }

    @Test
    void custoDaUltimaCompraMaiorQueODeFormacaoViraCustoSubiu() {
        // custo 8, última compra 10, preço 11: custo efetivo 10 → margem 9,1%
        var s = PrecificadorMargem.avaliar(produto("8.00", "10.00", "11.00"), null, cfg(Arredondamento.NENHUM)).orElseThrow();

        assertThat(s.motivo()).isEqualTo(Motivo.CUSTO_SUBIU);
        assertThat(s.custoEfetivo()).isEqualByComparingTo("10.00");
        assertThat(s.justificativa()).contains("custo de reposição subiu");
    }

    @Test
    void custoSubiuMasMargemAindaBoaNaoSugere() {
        assertThat(PrecificadorMargem.avaliar(produto("6.00", "6.50", "12.00"), null, cfg(Arredondamento.NENHUM))).isEmpty();
    }

    @Test
    void arredondamentoPsicologicoTerminaEmNoventa() {
        var s = PrecificadorMargem.avaliar(produto("10.00", null, "11.00"), null, cfg(Arredondamento.FINAL_90)).orElseThrow();

        assertThat(s.precoSugerido()).isEqualByComparingTo("13.90");
        assertThat(PrecificadorMargem.avaliar(produto("10.00", null, "11.00"), null, cfg(Arredondamento.FINAL_99)).orElseThrow().precoSugerido())
                .isEqualByComparingTo("13.99");
    }

    @Test
    void tetoDeReajusteLimitaAumentoGrande() {
        // custo 10, preço 8 (margem negativa): alvo 13,33 seria +66%; teto 30% = 10,40
        var s = PrecificadorMargem.avaliar(produto("10.00", null, "8.00"), null, cfg(Arredondamento.NENHUM)).orElseThrow();

        assertThat(s.precoSugerido()).isEqualByComparingTo("10.40");
        assertThat(s.precoSugerido()).isLessThanOrEqualTo(new BigDecimal("10.40"));
        assertThat(s.justificativa()).contains("teto de reajuste");
    }

    @Test
    void tetoComArredondamentoNuncaUltrapassaOTeto() {
        // teto = 10,40; com FINAL_90 o vizinho acima (10,90) estouraria → usa o abaixo (9,90 < preço atual 8? não: 9,90 > 8)
        var s = PrecificadorMargem.avaliar(produto("10.00", null, "8.00"), null, cfg(Arredondamento.FINAL_90)).orElseThrow();

        assertThat(s.precoSugerido()).isLessThanOrEqualTo(new BigDecimal("10.40"));
        assertThat(s.precoSugerido()).isGreaterThan(new BigDecimal("8.00"));
        assertThat(s.precoSugerido().remainder(BigDecimal.ONE)).isEqualByComparingTo("0.90");
    }

    @Test
    void estoqueParadoComMargemBoaSugerePromocao() {
        var s = PrecificadorMargem.avaliar(produto("6.00", null, "12.00"), new Parado(new BigDecimal("40"), new BigDecimal("240.00")),
                cfg(Arredondamento.FINAL_90)).orElseThrow();

        assertThat(s.motivo()).isEqualTo(Motivo.ESTOQUE_PARADO);
        assertThat(s.precoSugerido()).isEqualByComparingTo("10.90"); // 12 × 0,90 = 10,80 → X,90 mais próximo (10,90; descer para 9,90 daria 17% de desconto)
        assertThat(s.margemSugerida()).isLessThan(s.margemAtual());
        assertThat(s.quantidadeParada()).isEqualByComparingTo("40");
    }

    @Test
    void promocaoNaoPassaDoPisoDeMargem() {
        // custo 11, preço 12 → margem 8,3% (≥ 15%? não, é < 15%): vira reajuste, então testa com margem mínima baixa
        var barato = new PrecoMargemProperties(new BigDecimal("0.05"), new BigDecimal("0.25"), new BigDecimal("0.05"), new BigDecimal("0.30"),
                new BigDecimal("0.10"), new BigDecimal("0.01"), Arredondamento.NENHUM, 60, 2000, 200, 10, 4000);
        // custo 11,00, preço 12,00 → margem 8,33% (≥ 5%); promoção de 10% daria 10,80 < piso 11,58 (margem 5%)
        var s = PrecificadorMargem.avaliar(produto("11.00", null, "12.00"), new Parado(new BigDecimal("5"), null), barato).orElseThrow();

        assertThat(s.motivo()).isEqualTo(Motivo.ESTOQUE_PARADO);
        assertThat(s.margemSugerida()).isGreaterThanOrEqualTo(new BigDecimal("0.05"));
        assertThat(s.precoSugerido()).isLessThan(new BigDecimal("12.00"));
        assertThat(s.justificativa()).contains("margem mínima de promoção");
    }

    @Test
    void semEspacoParaPromoverNaoSugere() {
        var barato = new PrecoMargemProperties(new BigDecimal("0.01"), new BigDecimal("0.25"), new BigDecimal("0.05"), new BigDecimal("0.30"),
                new BigDecimal("0.10"), new BigDecimal("0.01"), Arredondamento.NENHUM, 60, 2000, 200, 10, 4000);
        // margem 4% (≥ mínimo 1%) já abaixo do piso de promoção (5%): piso 10,53 > preço 10,40 → nada a fazer
        assertThat(PrecificadorMargem.avaliar(produto("10.00", null, "10.40"), new Parado(new BigDecimal("5"), null), barato)).isEmpty();
    }

    @Test
    void margemBaixaTemPrioridadeSobreEstoqueParado() {
        var s = PrecificadorMargem.avaliar(produto("10.00", null, "11.00"), new Parado(new BigDecimal("9"), null), cfg(Arredondamento.NENHUM)).orElseThrow();

        assertThat(s.motivo()).isEqualTo(Motivo.MARGEM_BAIXA);
    }

    @Test
    void arredondarEscolheOVizinhoCertoParaCimaEParaBaixo() {
        assertThat(PrecificadorMargem.arredondar(new BigDecimal("13.33"), true, Arredondamento.FINAL_90)).isEqualByComparingTo("13.90");
        assertThat(PrecificadorMargem.arredondar(new BigDecimal("13.95"), true, Arredondamento.FINAL_90)).isEqualByComparingTo("14.90");
        assertThat(PrecificadorMargem.arredondar(new BigDecimal("13.95"), false, Arredondamento.FINAL_90)).isEqualByComparingTo("13.90");
        assertThat(PrecificadorMargem.arredondar(new BigDecimal("13.50"), false, Arredondamento.FINAL_90)).isEqualByComparingTo("12.90");
        assertThat(PrecificadorMargem.arredondar(new BigDecimal("13.01"), true, Arredondamento.FINAL_99)).isEqualByComparingTo("13.99");
    }
}
