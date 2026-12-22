package br.com.cactusdigital.erp.agentes.qualidade;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoQualidade;
import java.util.List;
import org.junit.jupiter.api.Test;

class DetectorDuplicadosTest {

    private static ProdutoQualidade p(long id, String nome, String gtin) {
        return new ProdutoQualidade(id, nome, gtin, "C" + id, "09012100", 1L, "UN", 1L, "M", 1L, "G", null);
    }

    @Test
    void mesmoGtinOuDescricaoEquivalenteSaoSinalizadosSemCorrecao() {
        List<Achado> achados = DetectorDuplicados.detectar(List.of(
                p(1, "Café Melitta 500g", "7891000100103"),
                p(2, "Outro nome qualquer", "7891000100103"),
                p(3, "CAFE MELITTA 500 G", null),
                p(4, "Açúcar Cristal 1kg", null)), 10);

        assertThat(achados).extracting(Achado::produtoId).containsExactlyInAnyOrder(1L, 2L, 3L);
        Achado primeiro = achados.stream().filter(a -> a.produtoId() == 1L).findFirst().orElseThrow();
        assertThat(primeiro.relacionados()).isEqualTo("2,3");
        assertThat(primeiro.tipo()).isEqualTo(ProblemaQualidade.DUPLICADO_PROVAVEL);
        assertThat(achados).allSatisfy(a -> {
            assertThat(a.campo()).isNull();
            assertThat(a.valorSugerido()).isNull();
            assertThat(a.justificativa()).contains("Nada é mesclado");
        });
    }

    @Test
    void gtinInvalidoNaoAgrupa() {
        List<Achado> achados = DetectorDuplicados.detectar(List.of(p(1, "Produto A", "0000"), p(2, "Produto B", "0000")), 10);

        assertThat(achados).isEmpty();
    }

    @Test
    void limitaOsRelacionadosListados() {
        List<ProdutoQualidade> todos = new java.util.ArrayList<>();
        for (long i = 1; i <= 6; i++) {
            todos.add(p(i, "Arroz Tipo 1 5kg", null));
        }

        Achado a = DetectorDuplicados.detectar(todos, 3).stream().filter(x -> x.produtoId() == 1L).findFirst().orElseThrow();

        assertThat(a.relacionados()).isEqualTo("2,3,4");
        assertThat(a.justificativa()).contains("e outros 2");
    }
}
