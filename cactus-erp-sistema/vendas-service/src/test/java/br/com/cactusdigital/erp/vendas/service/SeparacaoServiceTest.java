package br.com.cactusdigital.erp.vendas.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.vendas.dto.ConferenciaRequest;
import br.com.cactusdigital.erp.vendas.entity.SituacaoVenda;
import br.com.cactusdigital.erp.vendas.entity.VendaCabecalho;
import br.com.cactusdigital.erp.vendas.entity.VendaItem;
import br.com.cactusdigital.erp.vendas.repository.VendaCabecalhoRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SeparacaoServiceTest {

    private final VendaCabecalhoRepository repository = mock(VendaCabecalhoRepository.class);
    private final SeparacaoService service = new SeparacaoService(repository);

    private void vendaCom(SituacaoVenda situacao) {
        VendaItem item = VendaItem.builder().produtoId(7L).quantidade(new BigDecimal("2.000000")).build();
        item.setId(10L);
        VendaCabecalho venda = VendaCabecalho.builder().situacao(situacao).itens(new ArrayList<>(List.of(item))).build();
        when(repository.buscarParaAtualizar(1L)).thenReturn(Optional.of(venda));
    }

    private static ConferenciaRequest leitura(String quantidade, boolean concluir) {
        return new ConferenciaRequest(List.of(new ConferenciaRequest.Item(10L, new BigDecimal(quantidade))), concluir);
    }

    @Test
    void concluiSomenteQuandoConfereTudo() {
        vendaCom(SituacaoVenda.CONFIRMADA);
        assertThrows(BusinessException.class, () -> service.conferir(1L, leitura("1", true)));
        assertThrows(BusinessException.class, () -> service.conferir(1L, leitura("3", false)));
        assertNotNull(service.conferir(1L, leitura("2", true)).concluidaEm());
        assertThrows(ConflictException.class, () -> service.conferir(1L, leitura("2", false)));
    }

    @Test
    void vendaNaoConfirmadaNaoEhSeparada() {
        vendaCom(SituacaoVenda.RASCUNHO);
        assertThrows(ConflictException.class, () -> service.conferir(1L, leitura("1", false)));
    }

    @Test
    void gravaParcial() {
        vendaCom(SituacaoVenda.CONFIRMADA);
        assertEquals(new BigDecimal("1"), service.conferir(1L, leitura("1", false)).itens().get(0).quantidadeConferida());
    }
}
