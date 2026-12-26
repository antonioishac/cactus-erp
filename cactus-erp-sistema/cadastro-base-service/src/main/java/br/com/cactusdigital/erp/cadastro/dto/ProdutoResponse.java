package br.com.cactusdigital.erp.cadastro.dto;

import br.com.cactusdigital.erp.cadastro.entity.Csosn;
import br.com.cactusdigital.erp.cadastro.entity.CstIcms;
import br.com.cactusdigital.erp.cadastro.entity.IndicadorArredondamentoTruncamento;
import br.com.cactusdigital.erp.cadastro.entity.IndicadorProprioTerceiro;
import br.com.cactusdigital.erp.cadastro.entity.TipoItemSped;
import br.com.cactusdigital.erp.common.domain.Situacao;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProdutoResponse(
        Long id,
        Long produtoUnidadeId,
        String produtoUnidadeSigla,
        Long produtoMarcaId,
        String produtoMarcaNome,
        Long produtoSubgrupoId,
        String produtoSubgrupoNome,
        Long produtoGrupoId,
        String produtoGrupoNome,
        Long produtoTipoId,
        String produtoTipoDescricao,
        String gtin,
        String codigoInterno,
        String nome,
        String descricao,
        String descricaoPdv,

        Long ncmId,
        String ncmCodigo,
        Long cestId,
        String cestCodigo,
        Long grupoTributarioId,
        String grupoTributarioNome,
        TipoItemSped tipoItemSped,
        IndicadorArredondamentoTruncamento iat,
        IndicadorProprioTerceiro ippt,
        boolean exigeVerificacaoIdade,
        boolean controlaLote,
        boolean controlaValidade,
        boolean controlaSerie,
        String totalizadorParcial,
        Integer codigoBalanca,
        String pafPSt,

        BigDecimal valorCusto,
        BigDecimal valorCompra,
        BigDecimal valorVenda,
        BigDecimal estoqueMinimo,
        BigDecimal estoqueMaximo,

        CstIcms cstIcmsPadrao,
        Csosn csosnPadrao,
        BigDecimal aliquotaIcmsPadrao,
        BigDecimal aliquotaIpiPadrao,
        BigDecimal aliquotaPisPadrao,
        BigDecimal aliquotaCofinsPadrao,
        BigDecimal aliquotaIssqnPadrao,
        Instant dataResolucaoPadrao,
        String cstIbsCbsPadrao,
        String classificacaoIbsCbsPadrao,
        BigDecimal percentualReducaoIbsPadrao,
        BigDecimal percentualReducaoCbsPadrao,

        Situacao situacao,
        List<ProdutoFaixaPrecoDTO> faixasPreco,
        List<ProdutoImagemDTO> imagens,
        List<ProdutoCodigoBarrasDTO> codigosBarras,
        Instant dataCriacao,
        Instant dataAtualizacao) {

    /** Para quem não tem CUSTO_CONSULTAR. */
    public ProdutoResponse semCusto() {
        return new ProdutoResponse(
                id, produtoUnidadeId, produtoUnidadeSigla, produtoMarcaId, produtoMarcaNome, produtoSubgrupoId,
                produtoSubgrupoNome, produtoGrupoId, produtoGrupoNome, produtoTipoId, produtoTipoDescricao, gtin,
                codigoInterno, nome, descricao, descricaoPdv, ncmId, ncmCodigo, cestId, cestCodigo, grupoTributarioId,
                grupoTributarioNome, tipoItemSped, iat, ippt, exigeVerificacaoIdade, controlaLote, controlaValidade,
                controlaSerie, totalizadorParcial, codigoBalanca, pafPSt, null, null, valorVenda, estoqueMinimo,
                estoqueMaximo, cstIcmsPadrao, csosnPadrao, aliquotaIcmsPadrao, aliquotaIpiPadrao, aliquotaPisPadrao,
                aliquotaCofinsPadrao, aliquotaIssqnPadrao, dataResolucaoPadrao, cstIbsCbsPadrao,
                classificacaoIbsCbsPadrao, percentualReducaoIbsPadrao, percentualReducaoCbsPadrao, situacao,
                faixasPreco, imagens, codigosBarras, dataCriacao, dataAtualizacao);
    }
}
