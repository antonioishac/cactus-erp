package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.producao.entity.OrigemOrdem;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * {@code materiais}, {@code apontamentos} e {@code custo} só vêm no detalhe. {@code empenhado} é o que todas as ordens
 * liberadas da empresa ainda vão consumir do insumo.
 */
public record OrdemResponse(Long id, Long empresaId, Long fichaId, Long produtoId, Long depositoInsumoId,
        Long depositoAcabadoId, BigDecimal quantidadePlanejada, BigDecimal quantidadeProduzida, BigDecimal quantidadeRefugo,
        SituacaoOrdem situacao, OrigemOrdem origem, Long origemId, LocalDate dataPrevista, String observacao,
        List<Material> materiais, List<ApontamentoResponse> apontamentos, Custo custo, List<Operacao> operacoes) {

    public record Material(Long produtoId, BigDecimal quantidadePrevista, BigDecimal quantidadeConsumida,
            BigDecimal custoConsumido, BigDecimal empenhado) {
    }

    /** Custo real de material. {@code unitarioReal} = material ÷ quantidade boa (refugo encarece a unidade boa). */
    public record Custo(BigDecimal previstoUnitario, BigDecimal materialReal, BigDecimal unitarioReal,
            BigDecimal variacaoPercentual, boolean completo, BigDecimal operacaoReal) {
    }

    /** Tempo por centro de trabalho: previsto na ordem x apontado. */
    public record Operacao(Long centroId, String centro, BigDecimal minutosPrevistos, BigDecimal minutosApontados) {
    }
}
