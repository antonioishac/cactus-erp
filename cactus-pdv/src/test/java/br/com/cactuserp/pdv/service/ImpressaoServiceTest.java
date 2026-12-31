package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.PdvVendaDetalhe;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class ImpressaoServiceTest {

    private final ImpressaoService service = new ImpressaoService(null, null, null, null, null);

    private static PdvVendaDetalhe item(String vendedor) {
        PdvVendaDetalhe d = new PdvVendaDetalhe();
        d.setQuantidade(BigDecimal.ONE);
        d.setValorUnitario(BigDecimal.TEN);
        d.setValorTotal(BigDecimal.TEN);
        d.setNomeVendedor(vendedor);
        return d;
    }

    private String imprimir(PdvVendaCabecalho cupom, PdvVendaDetalhe... itens) {
        cupom.setValorTotalDocumento(BigDecimal.TEN);
        EscPosBuilder b = new EscPosBuilder();
        service.montarCupom(b, cupom, List.of(itens), List.of());
        return new String(b.build(), StandardCharsets.ISO_8859_1);
    }

    @Test
    void cupomMostraVendedorDaVendaESoODoItemQuandoDifere() {
        PdvVendaCabecalho cupom = new PdvVendaCabecalho();
        cupom.setNomeVendedor("Ana");

        String texto = imprimir(cupom, item("Ana"), item("Bia"), item(null));

        assertThat(texto).containsOnlyOnce("Vendedor: Ana").containsOnlyOnce("  Vendedor: Bia");
    }

    @Test
    void cupomMostraNomeEValorDaOferta() {
        PdvVendaDetalhe d = item(null);
        d.setValorDescontoOferta(new BigDecimal("2.50"));
        d.setNomeOferta("Leve 3 pague 2");

        assertThat(imprimir(new PdvVendaCabecalho(), d)).contains("  Leve 3 pague 2: -").contains("2,50");
    }

    @Test
    void validadeDaPreVendaContaEmDiasEZeroDesliga() {
        var desde = java.time.LocalDateTime.of(2026, 12, 28, 18, 0);

        assertThat(ImpressaoService.validadePreVenda(desde, 7)).isEqualTo("2027-01-04");
        assertThat(ImpressaoService.validadePreVenda(desde, 0)).isNull();
    }

    @Test
    void cupomSemVendedorNaoImprimeALinha() {
        assertThat(imprimir(new PdvVendaCabecalho(), item(null))).doesNotContain("Vendedor");
    }
}
