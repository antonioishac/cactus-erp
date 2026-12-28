package br.com.cactusdigital.erp.bi.service;

import br.com.cactusdigital.erp.bi.dto.AgregadoDimensao;
import br.com.cactusdigital.erp.bi.dto.CanalVenda;
import br.com.cactusdigital.erp.bi.dto.FaturamentoComparativoResponse;
import br.com.cactusdigital.erp.bi.dto.FaturamentoDimensaoItemResponse;
import br.com.cactusdigital.erp.bi.dto.FaturamentoDimensaoResponse;
import br.com.cactusdigital.erp.bi.dto.FaturamentoIndicadorResponse;
import br.com.cactusdigital.erp.bi.dto.MargemDiariaResponse;
import br.com.cactusdigital.erp.bi.dto.PeriodoResponse;
import br.com.cactusdigital.erp.bi.dto.Variacao;
import br.com.cactusdigital.erp.bi.entity.DimensaoFaturamento;
import br.com.cactusdigital.erp.bi.repository.FaturamentoDimensaoDiarioRepository;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Leitura do cubo de faturamento por vendedor / produto / forma de pagamento e comparativo com o
 * período imediatamente anterior (mesma duração). Ranking agregado e paginado no banco; o período
 * anterior das linhas da página vem numa única consulta em lote (sem N+1).
 */
@Service
@RequiredArgsConstructor
public class FaturamentoDimensaoService {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final FaturamentoDimensaoDiarioRepository repository;
    private final IndicadoresService indicadoresService;

    @Transactional(readOnly = true)
    public FaturamentoDimensaoResponse ranking(DimensaoFaturamento dimensao, LocalDate inicio, LocalDate fim,
                                               Long empresaId, CanalVenda canal, boolean comparar, boolean comCusto, Pageable pageable) {
        PeriodoResponse periodo = PeriodoResponse.validado(inicio, fim);
        String canalFiltro = canal != null ? canal.name() : null;
        // A ordem do ranking é fixa na query (maior valor primeiro); só a paginação vem do cliente.
        Pageable paginacao = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());

        Page<AgregadoDimensao> pagina = repository.ranking(dimensao, inicio, fim, empresaId, canalFiltro, paginacao);
        BigDecimal total = repository.total(dimensao, inicio, fim, empresaId, canalFiltro);

        PeriodoResponse anterior = null;
        BigDecimal totalAnterior = null;
        Map<String, BigDecimal> valorAnteriorPorChave = Map.of();
        if (comparar) {
            anterior = periodo.anterior();
            totalAnterior = repository.total(dimensao, anterior.inicio(), anterior.fim(), empresaId, canalFiltro);
            List<String> chaves = pagina.getContent().stream().map(AgregadoDimensao::chave).toList();
            if (!chaves.isEmpty()) {
                valorAnteriorPorChave = repository.porChaves(dimensao, anterior.inicio(), anterior.fim(), empresaId, canalFiltro, chaves)
                        .stream().collect(Collectors.toMap(AgregadoDimensao::chave, AgregadoDimensao::valor));
            }
        }

        Map<String, BigDecimal> anteriores = valorAnteriorPorChave;
        boolean comparando = comparar;
        List<FaturamentoDimensaoItemResponse> itens = pagina.getContent().stream()
                .map(linha -> toItem(linha, total, comparando, anteriores, comCusto))
                .toList();

        return new FaturamentoDimensaoResponse(periodo, anterior, total, totalAnterior,
                comparar ? Variacao.de(total, totalAnterior) : null, PageResponse.of(pagina, itens));
    }

    @Transactional(readOnly = true)
    public FaturamentoComparativoResponse comparativo(LocalDate inicio, LocalDate fim, Long empresaId, CanalVenda canal) {
        PeriodoResponse periodo = PeriodoResponse.validado(inicio, fim);
        PeriodoResponse anterior = periodo.anterior();
        FaturamentoIndicadorResponse atual = indicadoresService.faturamento(periodo.inicio(), periodo.fim(), empresaId, canal);
        FaturamentoIndicadorResponse anteriorResultado = indicadoresService.faturamento(anterior.inicio(), anterior.fim(), empresaId, canal);
        return new FaturamentoComparativoResponse(periodo, anterior, atual, anteriorResultado,
                Variacao.de(BigDecimal.valueOf(atual.quantidadeVendas()), BigDecimal.valueOf(anteriorResultado.quantidadeVendas())),
                Variacao.de(atual.valorBruto(), anteriorResultado.valorBruto()),
                Variacao.de(atual.valorLiquido(), anteriorResultado.valorLiquido()),
                Variacao.de(atual.ticketMedio(), anteriorResultado.ticketMedio()));
    }

    @Transactional(readOnly = true)
    public List<MargemDiariaResponse> margemDiaria(LocalDate inicio, LocalDate fim, Long empresaId, CanalVenda canal) {
        PeriodoResponse.validado(inicio, fim);
        return repository.porDia(inicio, fim, empresaId, canal != null ? canal.name() : null).stream()
                .map(linha -> {
                    BigDecimal custeado = (BigDecimal) linha[2];
                    BigDecimal custo = (BigDecimal) linha[3];
                    BigDecimal margem = margem(custeado, custo);
                    return new MargemDiariaResponse((LocalDate) linha[0], (BigDecimal) linha[1], custeado, custo, margem,
                            percentual(margem, custeado));
                }).toList();
    }

    private static BigDecimal margem(BigDecimal valorCusteado, BigDecimal custo) {
        return valorCusteado == null || custo == null ? null : valorCusteado.subtract(custo);
    }

    private static BigDecimal percentual(BigDecimal margem, BigDecimal base) {
        return margem == null || base.signum() == 0 ? null : margem.multiply(CEM).divide(base, 2, RoundingMode.HALF_UP);
    }

    private FaturamentoDimensaoItemResponse toItem(AgregadoDimensao linha, BigDecimal total, boolean comparar,
                                                   Map<String, BigDecimal> anteriores, boolean comCusto) {
        BigDecimal margem = comCusto ? margem(linha.valorCusteado(), linha.custo()) : null;
        BigDecimal participacao = total.signum() == 0 ? BigDecimal.ZERO
                : linha.valor().multiply(CEM).divide(total, 2, RoundingMode.HALF_UP);
        BigDecimal ticket = linha.quantidadeVendas() == 0 ? BigDecimal.ZERO
                : linha.valor().divide(BigDecimal.valueOf(linha.quantidadeVendas()), 2, RoundingMode.HALF_UP);
        BigDecimal valorAnterior = comparar ? anteriores.getOrDefault(linha.chave(), BigDecimal.ZERO) : null;
        return new FaturamentoDimensaoItemResponse(linha.chave(), linha.nome(), linha.quantidadeVendas(), linha.quantidadeItens(),
                linha.valor(), ticket, participacao, valorAnterior, comparar ? Variacao.de(linha.valor(), valorAnterior) : null,
                margem, percentual(margem, linha.valorCusteado()));
    }
}
