package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.entity.BloqueioEstoque;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.InspecaoQualidade;
import br.com.cactusdigital.erp.estoque.entity.MotivoBloqueio;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.PlanoInspecao;
import br.com.cactusdigital.erp.estoque.entity.SituacaoBloqueio;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInspecao;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.BloqueioEstoqueRepository;
import br.com.cactusdigital.erp.estoque.repository.InspecaoQualidadeRepository;
import br.com.cactusdigital.erp.estoque.repository.PlanoInspecaoRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Chamado dentro da transação do movimento: a entrada com plano de inspeção já nasce bloqueada. */
@Service
@RequiredArgsConstructor
public class QuarentenaQualidadeService {

    private final PlanoInspecaoRepository planos;
    private final InspecaoQualidadeRepository inspecoes;
    private final BloqueioEstoqueRepository bloqueios;
    private final SaldoEstoqueRepository saldos;

    /** Antes do estorno de uma entrada: devolve ao disponível o que ainda aguardava inspeção. */
    public void antesDoMovimento(EstoqueMovimentoRequest request, Deposito deposito) {
        List<OrigemMovimentoEstoque> origens = switch (request.origemTipo()) {
            case ESTORNO_PRODUCAO_ENTRADA -> List.of(OrigemMovimentoEstoque.PRODUCAO_ENTRADA);
            case ESTORNO_COMPRA -> List.of(OrigemMovimentoEstoque.COMPRA, OrigemMovimentoEstoque.COMPRA_NFE);
            default -> List.of();
        };
        if (origens.isEmpty() || request.origemId() == null) {
            return;
        }
        for (InspecaoQualidade inspecao : inspecoes.findByOrigemTipoInAndOrigemIdAndProdutoIdAndDepositoId(
                origens, request.origemId(), request.produtoId(), deposito.getId())) {
            if (inspecao.getSituacao() == SituacaoInspecao.REPROVADA) {
                throw new BusinessException(EstoqueErrorCode.BLOQUEIO_QUANTIDADE_INVALIDA,
                        "Entrada reprovada na inspeção e já descartada: não pode ser estornada");
            }
            if (inspecao.getSituacao() != SituacaoInspecao.PENDENTE) {
                continue;
            }
            var saldo = saldos.buscarParaAtualizar(request.produtoId(), deposito.getId()).orElseThrow();
            BloqueioEstoque bloqueio = bloqueios.travar(inspecao.getBloqueioId()).orElseThrow();
            saldo.setQuantidadeBloqueada(saldo.getQuantidadeBloqueada().subtract(bloqueio.getQuantidadePendente()));
            bloqueio.setQuantidadeLiberada(bloqueio.getQuantidadeLiberada().add(bloqueio.getQuantidadePendente()));
            bloqueio.setSituacao(SituacaoBloqueio.ENCERRADO);
            inspecao.setSituacao(SituacaoInspecao.CANCELADA);
            inspecao.setDataDecisao(Instant.now());
        }
    }

    public void depoisDoMovimento(EstoqueMovimentoRequest request, Deposito deposito) {
        OrigemMovimentoEstoque origem = request.origemTipo();
        boolean producao = origem == OrigemMovimentoEstoque.PRODUCAO_ENTRADA;
        if (!producao && origem != OrigemMovimentoEstoque.COMPRA && origem != OrigemMovimentoEstoque.COMPRA_NFE) {
            return;
        }
        PlanoInspecao plano = planos.findByEmpresaIdAndProdutoId(deposito.getEmpresaId(), request.produtoId()).orElse(null);
        if (plano == null || !plano.isAtivo() || !(producao ? plano.isInspecionarProducao() : plano.isInspecionarCompra())) {
            return;
        }
        var saldo = saldos.buscarParaAtualizar(request.produtoId(), deposito.getId()).orElseThrow();
        saldo.setQuantidadeBloqueada(saldo.getQuantidadeBloqueada().add(request.quantidade()));
        BloqueioEstoque bloqueio = new BloqueioEstoque();
        bloqueio.setProdutoId(request.produtoId());
        bloqueio.setDepositoId(deposito.getId());
        bloqueio.setMotivo(MotivoBloqueio.QUARENTENA);
        bloqueio.setObservacao("Aguardando inspeção de qualidade");
        bloqueio.setQuantidade(request.quantidade());
        bloqueio.setLoteId(request.loteId());
        bloqueio = bloqueios.save(bloqueio);
        InspecaoQualidade inspecao = new InspecaoQualidade();
        inspecao.setEmpresaId(deposito.getEmpresaId());
        inspecao.setProdutoId(request.produtoId());
        inspecao.setDepositoId(deposito.getId());
        inspecao.setBloqueioId(bloqueio.getId());
        inspecao.setOrigemTipo(origem);
        inspecao.setOrigemId(request.origemId());
        inspecao.setQuantidade(request.quantidade());
        inspecao.setChecklist(plano.isExigirChecklist() ? plano.getInstrucoes() : null);
        inspecao.setQuantidadeAmostra(amostra(request.quantidade(), plano.getAmostraPercentual()));
        inspecoes.save(inspecao);
    }

    /** Arredonda para cima; quantidade inteira gera amostra inteira. */
    static BigDecimal amostra(BigDecimal quantidade, BigDecimal percentual) {
        if (percentual == null) {
            return null;
        }
        int casas = quantidade.stripTrailingZeros().scale() <= 0 ? 0 : 6;
        return quantidade.multiply(percentual).divide(BigDecimal.valueOf(100), casas, RoundingMode.CEILING).min(quantidade);
    }
}
