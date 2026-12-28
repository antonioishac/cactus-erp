package br.com.cactusdigital.erp.producao.mapper;

import br.com.cactusdigital.erp.producao.dto.ApontamentoResponse;
import br.com.cactusdigital.erp.producao.dto.OrdemResponse;
import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.ApontamentoConsumo;
import br.com.cactusdigital.erp.producao.entity.ApontamentoHora;
import br.com.cactusdigital.erp.producao.entity.OrdemProducao;
import br.com.cactusdigital.erp.producao.entity.OrdemProducaoMaterial;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import br.com.cactusdigital.erp.producao.repository.ApontamentoRepository;
import br.com.cactusdigital.erp.producao.repository.OrdemProducaoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class OrdemMapper {

    private final OrdemProducaoRepository repository;
    private final ApontamentoRepository apontamentoRepository;

    public OrdemResponse resumo(OrdemProducao o) {
        return converter(o, null, null, null, null);
    }

    public OrdemResponse completa(OrdemProducao o, List<Apontamento> apontamentos) {
        List<Apontamento> validos = apontamentos.stream().filter(a -> a.getSituacao() == SituacaoApontamento.CONCLUIDO).toList();
        return converter(o, materiais(o, validos), apontamentos.stream().map(this::apontamento).toList(), custo(o, validos), operacoes(o, validos));
    }

    public ApontamentoResponse apontamento(Apontamento a) {
        return new ApontamentoResponse(a.getId(), a.getQuantidadeBoa(), a.getQuantidadeRefugo(), a.getMotivoRefugo(),
                a.getCustoMaterial(), a.isCustoCompleto(), a.getSituacao(), a.getMensagem(), a.getDataCriacao(),
                a.getCriadoPor(), a.getConsumos().stream()
                        .map(c -> new ApontamentoResponse.Consumo(c.getProdutoId(), c.getQuantidade(), c.getCustoUnitario(), c.getLotes()))
                        .toList(), a.getAvisoContabil(), a.getCustoOperacao(), a.getLoteCodigo(), a.getLoteValidade(),
                a.getCoprodutos().stream()
                        .map(c -> new ApontamentoResponse.Coproduto(c.getProdutoId(), c.getQuantidade(),
                                c.getPercentualCusto(), c.getCustoUnitario()))
                        .toList());
    }

    /** Previsto x consumido por insumo, incluindo o que foi consumido fora da ficha. */
    private List<OrdemResponse.Material> materiais(OrdemProducao o, List<Apontamento> validos) {
        Map<Long, List<ApontamentoConsumo>> consumos = validos.stream().flatMap(a -> a.getConsumos().stream())
                .collect(Collectors.groupingBy(ApontamentoConsumo::getProdutoId, LinkedHashMap::new, Collectors.toList()));
        Map<Long, BigDecimal> previstos = new LinkedHashMap<>();
        o.getMateriais().forEach(m -> previstos.put(m.getProdutoId(), m.getQuantidadePrevista()));
        consumos.keySet().forEach(id -> previstos.putIfAbsent(id, BigDecimal.ZERO));
        Map<Long, BigDecimal> empenhos = empenhos(o.getEmpresaId(), previstos);
        return previstos.entrySet().stream().map(e -> {
            List<ApontamentoConsumo> lista = consumos.getOrDefault(e.getKey(), List.of());
            return new OrdemResponse.Material(e.getKey(), e.getValue(),
                    soma(lista.stream().map(ApontamentoConsumo::getQuantidade).toList()),
                    soma(lista.stream().filter(c -> c.getCustoUnitario() != null)
                            .map(c -> c.getQuantidade().multiply(c.getCustoUnitario()).setScale(6, RoundingMode.HALF_UP))
                            .toList()),
                    empenhos.getOrDefault(e.getKey(), BigDecimal.ZERO));
        }).toList();
    }

    /** Previsto menos consumido de cada ordem aberta, nunca negativo. */
    private Map<Long, BigDecimal> empenhos(Long empresaId, Map<Long, BigDecimal> insumos) {
        if (insumos.isEmpty()) {
            return Map.of();
        }
        List<OrdemProducaoMaterial> abertos = repository.materiaisEmAberto(empresaId, insumos.keySet());
        if (abertos.isEmpty()) {
            return Map.of();
        }
        Map<String, BigDecimal> consumido = apontamentoRepository
                .findByOrdemIdInAndSituacao(abertos.stream().map(m -> m.getOrdem().getId()).distinct().toList(),
                        SituacaoApontamento.CONCLUIDO)
                .stream()
                .flatMap(a -> a.getConsumos().stream())
                .collect(Collectors.toMap(c -> c.getApontamento().getOrdem().getId() + ":" + c.getProdutoId(),
                        ApontamentoConsumo::getQuantidade, BigDecimal::add));
        return abertos.stream().collect(Collectors.toMap(OrdemProducaoMaterial::getProdutoId,
                m -> m.getQuantidadePrevista()
                        .subtract(consumido.getOrDefault(m.getOrdem().getId() + ":" + m.getProdutoId(), BigDecimal.ZERO))
                        .max(BigDecimal.ZERO),
                BigDecimal::add));
    }

    private static List<OrdemResponse.Operacao> operacoes(OrdemProducao o, List<Apontamento> validos) {
        Map<Long, String> nomes = new LinkedHashMap<>();
        Map<Long, BigDecimal> previstos = new LinkedHashMap<>();
        Map<Long, BigDecimal> apontados = new LinkedHashMap<>();
        o.getOperacoes().forEach(p -> {
            nomes.put(p.getCentro().getId(), p.getCentro().getNome());
            previstos.merge(p.getCentro().getId(), p.getMinutosPrevistos(), BigDecimal::add);
        });
        validos.forEach(a -> a.getHoras().forEach(h -> {
            nomes.put(h.getCentro().getId(), h.getCentro().getNome());
            apontados.merge(h.getCentro().getId(), h.getMinutos(), BigDecimal::add);
        }));
        return nomes.entrySet().stream().map(e -> new OrdemResponse.Operacao(e.getKey(), e.getValue(),
                previstos.getOrDefault(e.getKey(), BigDecimal.ZERO), apontados.getOrDefault(e.getKey(), BigDecimal.ZERO)))
                .toList();
    }

    private static OrdemResponse.Custo custo(OrdemProducao o, List<Apontamento> validos) {
        BigDecimal material = soma(validos.stream().map(Apontamento::getCustoMaterial).toList());
        BigDecimal operacao = soma(validos.stream().map(Apontamento::getCustoOperacao).toList());
        BigDecimal boa = o.getQuantidadeProduzida();
        BigDecimal unitario = boa.signum() > 0 ? soma(validos.stream().map(Apontamento::custoPrincipal).toList()).divide(boa, 6, RoundingMode.HALF_UP) : null;
        BigDecimal previsto = o.getCustoPrevistoUnitario();
        BigDecimal variacao = variacao(previsto, unitario);
        return new OrdemResponse.Custo(previsto, material, unitario, variacao,
                validos.stream().allMatch(Apontamento::isCustoCompleto), operacao, componentes(o, validos));
    }

    private static List<OrdemResponse.Componente> componentes(OrdemProducao o, List<Apontamento> validos) {
        BigDecimal operacaoPrevista = soma(o.getOperacoes().stream()
                .map(p -> porHora(p.getMinutosPrevistos(), p.getCustoHora())).toList());
        BigDecimal maquinaPrevista = soma(o.getOperacoes().stream()
                .map(p -> porHora(p.getMinutosPrevistos(), p.getCustoMaquinaHora())).toList());
        BigDecimal indiretoPrevisto = soma(o.getOperacoes().stream()
                .map(p -> porHora(p.getMinutosPrevistos(), p.getCustoIndiretoHora())).toList());
        BigDecimal materialPrevisto = o.getCustoPrevistoUnitario() == null ? null : o.getCustoPrevistoUnitario()
                .multiply(o.getQuantidadePlanejada()).subtract(operacaoPrevista).max(BigDecimal.ZERO);

        List<ApontamentoHora> horas = validos.stream().flatMap(a -> a.getHoras().stream()).toList();
        BigDecimal maquina = soma(horas.stream().map(h -> porHora(h.getMinutos(), h.getCustoMaquinaHora())).toList());
        BigDecimal indireto = soma(horas.stream().map(h -> porHora(h.getMinutos(), h.getCustoIndiretoHora())).toList());
        BigDecimal operacao = soma(validos.stream().map(Apontamento::getCustoOperacao).toList());
        BigDecimal material = soma(validos.stream().map(Apontamento::getCustoMaterial).toList());

        BigDecimal planejada = o.getQuantidadePlanejada();
        BigDecimal boa = o.getQuantidadeProduzida();
        return List.of(
                componente("MATERIAL", materialPrevisto, planejada, material, boa),
                componente("MAO_DE_OBRA", operacaoPrevista.subtract(maquinaPrevista).subtract(indiretoPrevisto), planejada,
                        operacao.subtract(maquina).subtract(indireto), boa),
                componente("MAQUINA", maquinaPrevista, planejada, maquina, boa),
                componente("INDIRETOS", indiretoPrevisto, planejada, indireto, boa));
    }

    private static OrdemResponse.Componente componente(String nome, BigDecimal previstoTotal, BigDecimal planejada,
            BigDecimal realTotal, BigDecimal boa) {
        BigDecimal previsto = previstoTotal == null ? null : previstoTotal.divide(planejada, 6, RoundingMode.HALF_UP);
        BigDecimal real = boa.signum() > 0 ? realTotal.divide(boa, 6, RoundingMode.HALF_UP) : null;
        return new OrdemResponse.Componente(nome, previsto, realTotal, real, variacao(previsto, real));
    }

    private static BigDecimal variacao(BigDecimal previsto, BigDecimal real) {
        return real == null || previsto == null || previsto.signum() == 0 ? null
                : real.subtract(previsto).movePointRight(2).divide(previsto, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal porHora(BigDecimal minutos, BigDecimal custoHora) {
        return minutos.multiply(custoHora).divide(BigDecimal.valueOf(60), 6, RoundingMode.HALF_UP);
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static OrdemResponse converter(OrdemProducao o, List<OrdemResponse.Material> materiais,
            List<ApontamentoResponse> apontamentos, OrdemResponse.Custo custo,
            List<OrdemResponse.Operacao> operacoes) {
        return new OrdemResponse(o.getId(), o.getEmpresaId(), o.getFichaId(), o.getProdutoId(), o.getDepositoInsumoId(),
                o.getDepositoAcabadoId(), o.getQuantidadePlanejada(), o.getQuantidadeProduzida(), o.getQuantidadeRefugo(),
                o.getSituacao(), o.getOrigem(), o.getOrigemId(), o.getDataPrevista(), o.getObservacao(), materiais, apontamentos,
                custo, operacoes);
    }
}
