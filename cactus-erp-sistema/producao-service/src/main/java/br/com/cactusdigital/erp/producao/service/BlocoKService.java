package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import br.com.cactusdigital.erp.producao.dto.BlocoKPreviaResponse;
import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.OrdemProducao;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.repository.ApontamentoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Prévia de K230 (itens produzidos) e K235 (insumos consumidos) a partir dos apontamentos concluídos. Mostra o
 * estado atual: apontamento estornado depois do período não aparece.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BlocoKService {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final ApontamentoRepository apontamentos;
    private final ProdutoCatalogo catalogo;

    private record ChaveConsumo(Long ordemId, LocalDate data, Long produtoId) {
    }

    public BlocoKPreviaResponse previa(Long empresaId, LocalDate de, LocalDate ate) {
        if (ate.isBefore(de) || ChronoUnit.DAYS.between(de, ate) > 30) {
            throw new BusinessException(ProducaoErrorCode.BLOCO_K_PERIODO_INVALIDO);
        }
        var doPeriodo = apontamentos.doPeriodo(empresaId,
                List.of(SituacaoApontamento.CONCLUIDO, SituacaoApontamento.PENDENTE, SituacaoApontamento.ESTORNANDO),
                de.atStartOfDay(FUSO).toInstant(), ate.plusDays(1).atStartOfDay(FUSO).toInstant());
        List<String> avisos = new ArrayList<>();
        doPeriodo.stream().filter(a -> a.getSituacao() != SituacaoApontamento.CONCLUIDO).forEach(a -> avisos.add(
                "OP %d tem lançamento interrompido em %s: reprocesse antes de fechar o período"
                        .formatted(a.getOrdem().getId(), dia(a))));

        Map<OrdemProducao, List<Apontamento>> porOrdem = doPeriodo.stream()
                .filter(a -> a.getSituacao() == SituacaoApontamento.CONCLUIDO)
                .collect(Collectors.groupingBy(Apontamento::getOrdem, LinkedHashMap::new, Collectors.toList()));
        Map<Long, List<Apontamento>> historico = porOrdem.isEmpty() ? Map.of() : apontamentos
                .findByOrdemIdInAndSituacao(porOrdem.keySet().stream().map(OrdemProducao::getId).toList(),
                        SituacaoApontamento.CONCLUIDO)
                .stream().collect(Collectors.groupingBy(a -> a.getOrdem().getId()));

        Map<Long, ProdutoInfo> produtos = new HashMap<>();
        List<BlocoKPreviaResponse.Producao> k230 = new ArrayList<>();
        Map<ChaveConsumo, BigDecimal> consumos = new LinkedHashMap<>();
        Map<ChaveConsumo, Boolean> foraDoPlanejado = new HashMap<>();
        porOrdem.forEach((ordem, lancamentos) -> {
            var datas = historico.get(ordem.getId()).stream().map(BlocoKService::dia).sorted().toList();
            LocalDate fim = ordem.getSituacao() == SituacaoOrdem.CONCLUIDA && !datas.getLast().isAfter(ate)
                    ? datas.getLast() : null;
            BigDecimal boa = lancamentos.stream().map(Apontamento::getQuantidadeBoa)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            if (boa.signum() == 0) {
                avisos.add("OP %d só teve refugo no período: confira como escriturar".formatted(ordem.getId()));
            }
            ProdutoInfo acabado = produto(ordem.getProdutoId(), produtos, avisos);
            k230.add(new BlocoKPreviaResponse.Producao(ordem.getId(), ordem.getProdutoId(), acabado.codigoInterno(),
                    acabado.nome(), acabado.produtoUnidadeSigla(), datas.getFirst(), fim, boa));
            var planejados = ordem.getMateriais().stream().map(m -> m.getProdutoId()).collect(Collectors.toSet());
            lancamentos.forEach(a -> a.getConsumos().forEach(c -> {
                var chave = new ChaveConsumo(ordem.getId(), dia(a), c.getProdutoId());
                consumos.merge(chave, c.getQuantidade(), BigDecimal::add);
                foraDoPlanejado.put(chave, !planejados.contains(c.getProdutoId()));
            }));
        });
        var k235 = consumos.entrySet().stream().map(e -> {
            ProdutoInfo insumo = produto(e.getKey().produtoId(), produtos, avisos);
            return new BlocoKPreviaResponse.Consumo(e.getKey().ordemId(), e.getKey().data(), e.getKey().produtoId(),
                    insumo.codigoInterno(), insumo.nome(), insumo.produtoUnidadeSigla(), e.getValue(),
                    foraDoPlanejado.get(e.getKey()));
        }).toList();
        return new BlocoKPreviaResponse(k230, k235, avisos);
    }

    private static LocalDate dia(Apontamento a) {
        return LocalDate.ofInstant(a.getDataCriacao(), FUSO);
    }

    private ProdutoInfo produto(Long id, Map<Long, ProdutoInfo> cache, List<String> avisos) {
        return cache.computeIfAbsent(id, chave -> {
            try {
                return catalogo.buscar(chave);
            } catch (BusinessException e) {
                avisos.add("Produto %d sem dados do cadastro: %s".formatted(chave, e.getMessage()));
                return new ProdutoInfo(chave, null, null, null, null, null, null);
            }
        });
    }
}
