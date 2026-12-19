package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.repository.AgenteExecucaoRepository;
import java.time.LocalDate;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Quanto a empresa já gastou de tokens no mês (limite mensal e base de cobrança do add-on). */
@Service
@RequiredArgsConstructor
public class ConsumoService {

    private final AgenteExecucaoRepository execucoes;

    public long tokensNoMes(Long empresaId) {
        return execucoes.tokensDesde(empresaId, LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC));
    }
}
