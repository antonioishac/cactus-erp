package br.com.cactusdigital.erp.producao.integration;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import br.com.cactusdigital.erp.producao.dto.RemessaTerceiroDto;
import br.com.cactusdigital.erp.producao.service.RemessaTerceiroService;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

class RemessaTerceiroIntegrationTest extends BaseIntegrationTest {

    @MockitoBean ProdutoCatalogo catalogo;
    @Autowired RemessaTerceiroService service;

    @Test
    void retornoParcialBaixaSaldoENaoExcede() {
        when(catalogo.buscar(7L)).thenReturn(new ProdutoInfo(7L, "7", "Tecido", "M", null, null, null));
        LocalDate hoje = LocalDate.now();
        Long id = service.criar(new RemessaTerceiroDto(null, 1L, "Facção", 7L, null, null, BigDecimal.TEN, null, hoje,
                null, null, null)).id();

        service.retornar(id, 1L, new RemessaTerceiroDto.Retorno(hoje, new BigDecimal("4"), null));

        var pendentes = service.listar(1L, true, Pageable.ofSize(10)).getContent();
        assertThat(pendentes).singleElement().satisfies(r -> assertThat(r.saldo()).isEqualByComparingTo("6"));
        assertThatThrownBy(() -> service.retornar(id, 1L,
                new RemessaTerceiroDto.Retorno(hoje, new BigDecimal("7"), null))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.excluir(id, 1L)).isInstanceOf(BusinessException.class);
    }
}
