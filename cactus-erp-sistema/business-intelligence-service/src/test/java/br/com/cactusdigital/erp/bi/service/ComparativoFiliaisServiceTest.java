package br.com.cactusdigital.erp.bi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.bi.client.EmpresasDoUsuario;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDiarioRepository;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDimensaoDiarioRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ComparativoFiliaisServiceTest {

    private static final LocalDate DIA = LocalDate.of(2026, 3, 10);

    private final EmpresasDoUsuario empresas = mock(EmpresasDoUsuario.class);
    private final FaturamentoDiarioRepository faturamento = mock(FaturamentoDiarioRepository.class);
    private final FaturamentoDimensaoDiarioRepository dimensao = mock(FaturamentoDimensaoDiarioRepository.class);
    private final ComparativoFiliaisService service =
            new ComparativoFiliaisService(empresas, faturamento, dimensao, mock(JdbcTemplate.class));

    @Test
    void soConsultaFiliaisComAPermissao() {
        when(empresas.listar()).thenReturn(List.of(
                new EmpresasDoUsuario.Acesso(1L, Set.of("BI_CONSULTAR", "BI_COMPARAR_FILIAIS")),
                new EmpresasDoUsuario.Acesso(2L, Set.of("BI_CONSULTAR"))));

        var resposta = service.comparar(DIA, DIA, false);

        assertThat(resposta.filiais()).extracting(f -> f.empresaId()).containsExactly(1L);
        verify(faturamento).totaisPorEmpresa(eq(List.of(1L)), eq(DIA), eq(DIA));
        verifyNoInteractions(dimensao);
    }

    @Test
    void semPermissaoEmNenhumaFilialNaoLeNada() {
        when(empresas.listar()).thenReturn(List.of(new EmpresasDoUsuario.Acesso(2L, Set.of("BI_CONSULTAR"))));

        assertThat(service.comparar(DIA, DIA, true).filiais()).isEmpty();
        verifyNoInteractions(faturamento, dimensao);
    }
}
