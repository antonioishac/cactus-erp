package br.com.cactusdigital.erp.sincronizacao.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Payload achatado de produto pro PDV — campo a campo contra a tabela {@code PRODUTO} do
 * `MAPA DE SINCRONIZAÇÃO CAMPO A CAMPO` no CLAUDE.md. {@code cstIbsCbsPadrao}/{@code classificacaoIbsCbsPadrao}
 * (Reforma Tributária) alimentam o grupo IBS/CBS da NFC-e do PDV. Tributação já vem resolvida
 * ({@code cstIcmsPadrao}/{@code aliquota*Padrao}, cacheados no {@code Produto} do
 * cadastro-base-service) — o PDV nunca recalcula nada, só imprime.
 * <p>
 * {@code quantidadeEstoque} NÃO vem do cadastro-base-service (produto não guarda saldo
 * flat) — é composto aqui a partir do saldo agregado do controle-estoque-service (ver
 * {@code SincronizacaoPullService#pullProdutos}), somando todos os depósitos da loja.
 * <p>
 * {@code faixasPreco}/{@code imagens} são relayed verbatim (lista de mapas, não um DTO
 * espelho campo a campo) — este serviço não interpreta esses campos, só repassa.
 */
public record ProdutoSincronizacaoResponse(
        Long id,
        String gtin,
        String codigoInterno,
        String produtoUnidadeSigla,
        String produtoGrupoNome,
        String produtoSubgrupoNome,
        String produtoTipoDescricao,
        String nome,
        String descricao,
        String descricaoPdv,
        String ncmCodigo,
        String cestCodigo,
        String tipoItemSped,
        String iat,
        String ippt,
        boolean exigeVerificacaoIdade,
        String totalizadorParcial,
        Integer codigoBalanca,
        String pafPSt,
        BigDecimal valorCusto,
        BigDecimal valorCompra,
        BigDecimal valorVenda,
        BigDecimal estoqueMinimo,
        BigDecimal estoqueMaximo,
        String cstIcmsPadrao,
        String csosnPadrao,
        BigDecimal aliquotaIcmsPadrao,
        BigDecimal aliquotaIpiPadrao,
        BigDecimal aliquotaPisPadrao,
        BigDecimal aliquotaCofinsPadrao,
        BigDecimal aliquotaIssqnPadrao,
        String cstIbsCbsPadrao,
        String classificacaoIbsCbsPadrao,
        BigDecimal percentualReducaoIbsPadrao,
        BigDecimal percentualReducaoCbsPadrao,
        String situacao,
        BigDecimal quantidadeEstoque,
        List<Map<String, Object>> faixasPreco,
        List<Map<String, Object>> imagens,
        List<Map<String, Object>> codigosBarras,
        Instant dataAtualizacao) {

    /** Filial não vende o produto: vai como inativo, que o PDV já trata (não vende, mantém o histórico). */
    public ProdutoSincronizacaoResponse inativado() {
        return new ProdutoSincronizacaoResponse(
                id, gtin, codigoInterno, produtoUnidadeSigla, produtoGrupoNome, produtoSubgrupoNome, produtoTipoDescricao, nome, descricao, descricaoPdv, ncmCodigo, cestCodigo, tipoItemSped, iat, ippt, exigeVerificacaoIdade,
                totalizadorParcial, codigoBalanca, pafPSt, valorCusto, valorCompra, valorVenda, estoqueMinimo, estoqueMaximo,
                cstIcmsPadrao, csosnPadrao, aliquotaIcmsPadrao, aliquotaIpiPadrao, aliquotaPisPadrao, aliquotaCofinsPadrao,
                aliquotaIssqnPadrao, cstIbsCbsPadrao, classificacaoIbsCbsPadrao,
                percentualReducaoIbsPadrao, percentualReducaoCbsPadrao, "INATIVO", quantidadeEstoque, faixasPreco, imagens, codigosBarras,
                dataAtualizacao);
    }

    /** Reconstrói com {@code quantidadeEstoque} composto — o valor desserializado
     * direto do cadastro-base-service vem sempre nulo (o campo não existe lá). */
    public ProdutoSincronizacaoResponse comEstoque(BigDecimal quantidadeEstoque) {
        return new ProdutoSincronizacaoResponse(
                id, gtin, codigoInterno, produtoUnidadeSigla, produtoGrupoNome, produtoSubgrupoNome, produtoTipoDescricao, nome, descricao, descricaoPdv, ncmCodigo, cestCodigo, tipoItemSped, iat, ippt, exigeVerificacaoIdade,
                totalizadorParcial, codigoBalanca, pafPSt, valorCusto, valorCompra, valorVenda, estoqueMinimo, estoqueMaximo,
                cstIcmsPadrao, csosnPadrao, aliquotaIcmsPadrao, aliquotaIpiPadrao, aliquotaPisPadrao, aliquotaCofinsPadrao,
                aliquotaIssqnPadrao, cstIbsCbsPadrao, classificacaoIbsCbsPadrao,
                percentualReducaoIbsPadrao, percentualReducaoCbsPadrao, situacao, quantidadeEstoque, faixasPreco, imagens, codigosBarras,
                dataAtualizacao);
    }
}
