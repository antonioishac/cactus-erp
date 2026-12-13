package br.com.cactusdigital.erp.financeiro.dto;

import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record RecebivelCartaoResponse(
        Long id,
        Long empresaId,
        Long vendaRegistroId,
        String pdvDispositivoId,
        String tefTransacaoId,
        int parcela,
        int totalParcelas,
        ModalidadeRecebivel modalidade,
        String bandeira,
        String adquirente,
        String nsu,
        String autorizacao,
        String descricao,
        LocalDate dataVenda,
        LocalDate dataVencimento,
        BigDecimal valorBruto,
        BigDecimal percentualTaxa,
        BigDecimal valorTaxa,
        BigDecimal valorLiquido,
        SituacaoRecebivel situacao,
        LocalDate dataRecebimento,
        BigDecimal valorRecebido,
        Long contaBancariaId,
        String observacaoBaixa,
        boolean conciliado,
        LocalDate dataConciliacao,
        String referenciaConciliacao,
        Instant dataCancelamento) {
}
