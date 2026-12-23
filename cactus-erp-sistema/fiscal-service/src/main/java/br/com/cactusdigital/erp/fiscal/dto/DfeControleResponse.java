package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeControleNsu;
import java.time.Instant;

public record DfeControleResponse(
        Long empresaId,
        AmbienteFiscal ambiente,
        String ultimoNsu,
        String maximoNsu,
        String ultimoCodigoStatus,
        String ultimoMotivo,
        Instant ultimaConsulta,
        Instant proximaConsultaApos,
        boolean agendamentoAtivo) {

    public static DfeControleResponse de(DfeControleNsu c) {
        return new DfeControleResponse(c.getEmpresaId(), c.getAmbiente(), c.getUltimoNsu(), c.getMaximoNsu(), c.getUltimoCodigoStatus(),
                c.getUltimoMotivo(), c.getUltimaConsulta(), c.getProximaConsultaApos(), c.isAgendamentoAtivo());
    }
}
