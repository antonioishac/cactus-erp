package br.com.cactusdigital.erp.estoque.service;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisico;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisicoItem;
import br.com.cactusdigital.erp.estoque.entity.TipoInventario;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class ControleRelatorioTest {

    @Test
    void acuracidadeConsideraSoItensContados() {
        InventarioFisico inventario = InventarioFisico.builder().deposito(new Deposito())
                .tipo(TipoInventario.values()[0]).build();

        var linhas = ControleRelatorio.acuracidade(
                List.of(item(inventario, "5"), item(inventario, "4"), item(inventario, null)));

        assertThat(linhas).singleElement().satisfies(l -> assertThat(l)
                .containsEntry("itens", BigDecimal.valueOf(3))
                .containsEntry("divergentes", BigDecimal.ONE)
                .containsEntry("acuracidade", new BigDecimal("50.00")));
    }

    private static InventarioFisicoItem item(InventarioFisico inventario, String contada) {
        return InventarioFisicoItem.builder().inventario(inventario).quantidadeSistema(new BigDecimal("5"))
                .quantidadeContada(contada == null ? null : new BigDecimal(contada)).build();
    }
}
