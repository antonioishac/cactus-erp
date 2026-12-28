package br.com.cactusdigital.erp.fiscal.dto;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record NotaFiscalEletronicaResponse(
        Long id,
        Long vendaId,
        Long notaOrigemId,
        String chaveReferenciada,
        Long pedidoId,
        Long empresaId,
        Long clienteId,
        Long transportadoraId,
        String modelo,
        String serie,
        Long numero,
        String chaveAcesso,
        String protocoloAutorizacao,
        String protocoloCancelamento,
        Instant dataCancelamento,
        String justificativaCancelamento,
        Instant dataEmissao,
        AmbienteFiscal ambiente,
        BigDecimal valorTotal,
        BigDecimal valorBaseIbsCbs,
        BigDecimal valorIbsUf,
        BigDecimal valorIbsMunicipio,
        BigDecimal valorIbs,
        BigDecimal valorCbs,
        BigDecimal valorDiferimentoIbsUf,
        BigDecimal valorDiferimentoIbsMunicipio,
        BigDecimal valorDiferimentoCbs,
        SituacaoNotaFiscal situacao,
        String mensagemSefaz,
        String avisoSefaz,
        String codigoStatusSefaz,
        List<NotaFiscalEletronicaItemResponse> itens,
        OrientacaoSefaz orientacao,
        Instant integradoEm,
        String integracaoErro,
        Instant dataSaida,
        Integer volumesQuantidade,
        String volumesEspecie,
        BigDecimal pesoLiquido,
        BigDecimal pesoBruto) {
}
