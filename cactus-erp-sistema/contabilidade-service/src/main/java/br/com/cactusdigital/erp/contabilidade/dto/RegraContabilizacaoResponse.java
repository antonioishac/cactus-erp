package br.com.cactusdigital.erp.contabilidade.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import java.util.List;

public record RegraContabilizacaoResponse(
        Long id,
        Long empresaId,
        EventoContabil evento,
        String descricao,
        Long contaDebitoId,
        String contaDebitoCodigo,
        String contaDebitoNome,
        Long contaCreditoId,
        String contaCreditoCodigo,
        String contaCreditoNome,
        Long centroCustoId,
        String centroCustoNome,
        String historicoModelo,
        Situacao situacao,
        List<RegraPartidaResponse> partidas) {
}
