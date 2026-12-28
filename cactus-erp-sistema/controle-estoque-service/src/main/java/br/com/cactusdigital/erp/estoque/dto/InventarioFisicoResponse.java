package br.com.cactusdigital.erp.estoque.dto;

import br.com.cactusdigital.erp.estoque.entity.SituacaoInventario;
import br.com.cactusdigital.erp.estoque.entity.TipoInventario;
import java.time.Instant;
import java.util.List;

public record InventarioFisicoResponse(
        Long id,
        Long empresaId,
        Long depositoId,
        String depositoNome,
        TipoInventario tipo,
        SituacaoInventario situacao,
        Long responsavelId,
        Instant dataAbertura,
        Instant dataFechamento,
        List<InventarioFisicoItemResponse> itens,
        boolean porEndereco) {

    public InventarioFisicoResponse semSaldo() {
        return new InventarioFisicoResponse(id, empresaId, depositoId, depositoNome, tipo, situacao, responsavelId,
                dataAbertura, dataFechamento, itens.stream().map(InventarioFisicoItemResponse::semSaldo).toList(),
                porEndereco);
    }
}
