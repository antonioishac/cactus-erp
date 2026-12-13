package br.com.cactusdigital.erp.contabilidade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoRequest;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacao;
import br.com.cactusdigital.erp.contabilidade.mapper.ContabilidadeMapperImpl;
import br.com.cactusdigital.erp.contabilidade.repository.RegraContabilizacaoRepository;
import org.junit.jupiter.api.Test;

class RegraContabilizacaoServiceTest {

    private static final long EMPRESA = 1L;

    private final RegraContabilizacaoRepository repository = mock(RegraContabilizacaoRepository.class);
    private final PlanoContaService planoContaService = mock(PlanoContaService.class);
    private final CentroCustoService centroCustoService = mock(CentroCustoService.class);
    private final RegraContabilizacaoService service = new RegraContabilizacaoService(
            repository, planoContaService, centroCustoService, new ContabilidadeMapperImpl(), new RateioPartidasCalculator());

    private static RegraContabilizacaoRequest request(long debito, long credito) {
        return new RegraContabilizacaoRequest(EMPRESA, EventoContabil.COMPRA_RECEBIDA, null, debito, credito, null, "Compra {origemId}", null);
    }

    private static PlanoConta conta(long id, long empresa, boolean analitica) {
        return PlanoConta.builder().id(id).empresaId(empresa).codigo("1." + id).nome("Conta " + id).contaAnalitica(analitica).build();
    }

    @Test
    void criaRegraValida() {
        when(repository.existsByEmpresaIdAndEvento(EMPRESA, EventoContabil.COMPRA_RECEBIDA)).thenReturn(false);
        when(planoContaService.buscarEntidade(10L)).thenReturn(conta(10L, EMPRESA, true));
        when(planoContaService.buscarEntidade(20L)).thenReturn(conta(20L, EMPRESA, true));
        when(repository.save(any(RegraContabilizacao.class))).thenAnswer(i -> i.getArgument(0));

        var resposta = service.criar(request(10L, 20L));

        assertThat(resposta.contaDebitoId()).isEqualTo(10L);
        assertThat(resposta.contaCreditoId()).isEqualTo(20L);
        assertThat(resposta.situacao()).isNotNull();
    }

    @Test
    void recusaRegraDuplicadaParaOMesmoEvento() {
        when(repository.existsByEmpresaIdAndEvento(EMPRESA, EventoContabil.COMPRA_RECEBIDA)).thenReturn(true);

        assertThatThrownBy(() -> service.criar(request(10L, 20L))).isInstanceOf(ConflictException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void recusaDebitoIgualACredito() {
        assertThatThrownBy(() -> service.criar(request(10L, 10L))).isInstanceOf(BusinessException.class);
    }

    @Test
    void recusaContaSinteticaOuDeOutraEmpresa() {
        when(planoContaService.buscarEntidade(10L)).thenReturn(conta(10L, EMPRESA, false));
        assertThatThrownBy(() -> service.criar(request(10L, 20L))).isInstanceOf(BusinessException.class);

        when(planoContaService.buscarEntidade(10L)).thenReturn(conta(10L, 2L, true));
        assertThatThrownBy(() -> service.criar(request(10L, 20L))).isInstanceOf(BusinessException.class);
    }
}
