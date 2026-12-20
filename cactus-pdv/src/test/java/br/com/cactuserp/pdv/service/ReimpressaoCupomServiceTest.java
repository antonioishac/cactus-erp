package br.com.cactuserp.pdv.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactuserp.pdv.entity.Colaborador;
import br.com.cactuserp.pdv.entity.NivelAutorizacao;
import br.com.cactuserp.pdv.entity.PdvMovimento;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusVenda;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ReimpressaoCupomServiceTest {

    PdvVendaCabecalhoRepository repo = mock(PdvVendaCabecalhoRepository.class);
    ImpressaoService impressao = mock(ImpressaoService.class);
    JdbcTemplate jdbc = mock(JdbcTemplate.class);
    ReimpressaoCupomService service = new ReimpressaoCupomService(repo, impressao, jdbc);
    PdvMovimento mov = new PdvMovimento();
    PdvOperador operador = operador(1L, NivelAutorizacao.O);

    @BeforeEach
    void base() {
        when(jdbc.queryForObject(any(String.class), eq(Integer.class), any(Object[].class))).thenReturn(0);
    }

    static PdvOperador operador(long id, NivelAutorizacao n) {
        Colaborador c = new Colaborador();
        c.setNivelAutorizacao(n);
        PdvOperador o = new PdvOperador();
        o.setId(id);
        o.setColaborador(c);
        return o;
    }

    static PdvVendaCabecalho venda(long id, StatusVenda s) {
        PdvVendaCabecalho v = new PdvVendaCabecalho();
        v.setId(id);
        v.setStatusVenda(s);
        return v;
    }

    @Test
    void ultimaVendaImprimeEAudita() {
        when(repo.findByPdvMovimentoAndStatusVendaOrderByIdAsc(mov, StatusVenda.F))
                .thenReturn(List.of(venda(5, StatusVenda.F), venda(9, StatusVenda.F)));
        when(impressao.imprimirSegundaVia(any(), any())).thenReturn(true);

        assertThat(service.reimprimirUltima(null, mov, operador).getId()).isEqualTo(9L);
        verify(jdbc).update(any(String.class), any(), eq(9L), any(), eq(1L), eq(null), eq("ULTIMA"), eq(1));
    }

    @Test
    void porNumeroExigeGerenteOuSupervisor() {
        assertThatThrownBy(() -> service.reimprimirPorNumero(null, 7, operador, operador(2, NivelAutorizacao.O)))
                .isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> service.reimprimirPorNumero(null, 7, operador, null))
                .isInstanceOf(SecurityException.class);
        verify(impressao, never()).imprimirSegundaVia(any(), any());
    }

    @Test
    void porNumeroComGerenteImprimeEGravaAutorizador() {
        PdvOperador gerente = operador(3, NivelAutorizacao.G);
        when(repo.findById(7L)).thenReturn(Optional.of(venda(7, StatusVenda.F)));
        when(impressao.imprimirSegundaVia(any(), any())).thenReturn(true);

        service.reimprimirPorNumero(null, 7, operador, gerente);
        verify(jdbc).update(any(String.class), any(), eq(7L), any(), eq(1L), eq(3L), eq("NUMERO"), eq(1));
    }

    @Test
    void vendaNaoFinalizadaOuImpressoraIndisponivelNaoGeraAuditoria() {
        PdvOperador gerente = operador(3, NivelAutorizacao.G);
        when(repo.findById(7L)).thenReturn(Optional.of(venda(7, StatusVenda.C)));
        assertThatThrownBy(() -> service.reimprimirPorNumero(null, 7, operador, gerente))
                .isInstanceOf(IllegalStateException.class);

        when(repo.findById(8L)).thenReturn(Optional.of(venda(8, StatusVenda.F)));
        when(impressao.imprimirSegundaVia(any(), any())).thenReturn(false);
        assertThatThrownBy(() -> service.reimprimirPorNumero(null, 8, operador, gerente))
                .isInstanceOf(IllegalStateException.class);
        verify(jdbc, never()).update(any(String.class), any(Object[].class));
    }
}
