package br.com.cactusdigital.erp.compras.dto;

import br.com.cactusdigital.erp.compras.entity.ImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record ImportacaoNfeResumoResponse(
        Long id, Long empresaId, String chaveAcesso, String numero, String serie, LocalDate dataEmissao,
        String emitenteDocumento, String emitenteNome, BigDecimal valorTotal, SituacaoImportacaoNfe situacao,
        Long pedidoId, Instant dataCriacao, Instant dataConfirmacao) {

    public static ImportacaoNfeResumoResponse de(ImportacaoNfe i) {
        return new ImportacaoNfeResumoResponse(i.getId(), i.getEmpresaId(), i.getChaveAcesso(), i.getNumero(), i.getSerie(),
                i.getDataEmissao(), i.getEmitCnpj(), i.getEmitNome(), i.getValorTotal(), i.getSituacao(), i.getPedidoId(),
                i.getDataCriacao(), i.getDataConfirmacao());
    }
}
