package br.com.cactusdigital.erp.bi.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EtlRecenteTest {

    @Mock JdbcTemplate vendasJdbcTemplate;
    @Mock br.com.cactusdigital.erp.bi.repository.FaturamentoDiarioRepository faturamentoDiarioRepository;
    @Mock FaturamentoDimensaoEtlService faturamentoDimensaoEtlService;
    @Mock FaturamentoLojaColetor faturamentoLojaColetor;
    @InjectMocks EtlService service;

    @Test
    void cargaRecenteAtualizaTambemOsRankingsDoPainel() {
        ReflectionTestUtils.setField(service, "vendasJdbcTemplate", vendasJdbcTemplate);
        ReflectionTestUtils.setField(service, "fusoHorario", "America/Sao_Paulo");

        service.atualizarFaturamentoRecente();

        verify(faturamentoDimensaoEtlService).gerar(any(LocalDate.class), any(LocalDate.class));
    }
}
