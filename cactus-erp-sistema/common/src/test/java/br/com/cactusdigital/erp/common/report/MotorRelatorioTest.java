package br.com.cactusdigital.erp.common.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio.Filtro;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio.Operador;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio.Ordem;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class MotorRelatorioTest {

    record Item(String grupo, String produto, BigDecimal quantidade, BigDecimal custo) {
    }

    private static final List<ColunaRelatorio> COLUNAS = List.of(ColunaRelatorio.texto("grupo", "Grupo"),
            ColunaRelatorio.texto("produto", "Produto"), ColunaRelatorio.numero("quantidade", "Qtde", true),
            ColunaRelatorio.moeda("custo", "Custo", true).comoSigilosa());

    private static final List<Item> ITENS = List.of(item("B", "Sal", "1"), item("A", "Arroz", "2"),
            item("A", "=Feijao", "5"));

    private static Item item(String grupo, String produto, String quantidade) {
        return new Item(grupo, produto, new BigDecimal(quantidade), BigDecimal.TEN);
    }

    @Test
    void filtraOrdenaAgrupaESoma() {
        var consulta = new ConsultaRelatorio(List.of("produto", "quantidade"), List.of("grupo"),
                List.of(new Ordem("quantidade", true)),
                List.of(new Filtro("quantidade", Operador.MAIOR_IGUAL, List.of("2"))));

        var r = MotorRelatorio.executar(COLUNAS, ITENS, consulta, false);

        assertThat(r.linhas()).extracting(ResultadoRelatorio.Linha::rotulo)
                .containsExactly("Grupo: A", "", "", "Subtotal A", "Total geral");
        assertThat(r.linhas().get(1).valores().get("produto")).isEqualTo("=Feijao");
        assertThat(r.linhas().getLast().valores()).containsEntry("quantidade", new BigDecimal("7"));
        assertThat(r.totalRegistros()).isEqualTo(2);
    }

    @Test
    void semPermissaoNaoMostraNemFiltraCusto() {
        var tudo = new ConsultaRelatorio(null, null, null, null);
        assertThat(MotorRelatorio.executar(COLUNAS, ITENS, tudo, false).colunas())
                .extracting(ColunaRelatorio::chave).doesNotContain("custo");
        var porCusto = new ConsultaRelatorio(null, null, null,
                List.of(new Filtro("custo", Operador.IGUAL, List.of("10"))));
        assertThatThrownBy(() -> MotorRelatorio.executar(COLUNAS, ITENS, porCusto, false))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void exportaNosTresFormatos() {
        var r = MotorRelatorio.executar(COLUNAS, ITENS,
                new ConsultaRelatorio(null, List.of("grupo"), null, null), true);
        var engine = new ReportEngine();

        assertThat(new String(engine.gerarDinamico("Saldo", "", r, ReportFormat.CSV), StandardCharsets.UTF_8))
                .contains("Subtotal A", "'=Feijao");
        assertThat(engine.gerarDinamico("Saldo", "", r, ReportFormat.PDF)).startsWith('%', 'P', 'D', 'F');
        assertThat(engine.gerarDinamico("Saldo", "", r, ReportFormat.XLSX)).startsWith('P', 'K');
    }
}
