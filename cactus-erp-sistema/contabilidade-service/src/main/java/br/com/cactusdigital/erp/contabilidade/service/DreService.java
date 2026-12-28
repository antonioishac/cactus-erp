package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.report.ColunaRelatorio;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio;
import br.com.cactusdigital.erp.common.report.MotorRelatorio;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio;
import br.com.cactusdigital.erp.contabilidade.dto.DreResponse;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.TipoContaContabil;
import br.com.cactusdigital.erp.contabilidade.repository.PartidaContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.PlanoContaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * DRE gerencial a partir das partidas das contas RECEITA e DESPESA. Receita = crédito − débito
 * (conta redutora, como devoluções, sai negativa); despesa = débito − crédito. Não é a DRE
 * societária (a estrutura legal de grupos depende do contador).
 */
@Service
@RequiredArgsConstructor
public class DreService {

    private final PartidaContabilRepository partidaContabilRepository;
    private final PlanoContaRepository planoContaRepository;

    private static final List<ColunaRelatorio> COLUNAS = List.of(
            ColunaRelatorio.texto("secao", "Seção"),
            ColunaRelatorio.texto("conta", "Conta"),
            ColunaRelatorio.texto("grupo", "Grupo"),
            ColunaRelatorio.moeda("valor", "Período", true),
            ColunaRelatorio.moeda("valorAnterior", "Período anterior", true));

    @Transactional(readOnly = true)
    public DreResponse gerar(Long empresaId, LocalDate inicio, LocalDate fim) {
        return gerar(empresaId, inicio, fim, null);
    }

    /** Despesas entram negativas, para o total geral do arquivo ser o resultado. */
    public static ResultadoRelatorio paraRelatorio(DreResponse dre) {
        List<Map<String, Object>> linhas = new ArrayList<>();
        dre.receitas().forEach(l -> linhas.add(linha("1 - Receitas", l, BigDecimal.ONE)));
        dre.despesas().forEach(l -> linhas.add(linha("2 - Despesas", l, BigDecimal.ONE.negate())));
        return MotorRelatorio.executar(COLUNAS, linhas,
                new ConsultaRelatorio(List.of("conta", "grupo", "valor", "valorAnterior"), List.of("secao"), null, null), true);
    }

    private static Map<String, Object> linha(String secao, DreResponse.Linha l, BigDecimal sinal) {
        Map<String, Object> mapa = new HashMap<>();
        mapa.put("secao", secao);
        mapa.put("conta", l.codigo() + " - " + l.nome());
        mapa.put("grupo", l.grupo());
        mapa.put("valor", l.valor().multiply(sinal));
        mapa.put("valorAnterior", l.valorAnterior().multiply(sinal));
        return mapa;
    }

    /** {@code centroCustoId} nulo traz a empresa toda. */
    @Transactional(readOnly = true)
    public DreResponse gerar(Long empresaId, LocalDate inicio, LocalDate fim, Long centroCustoId) {
        boolean mesesCheios = inicio.getDayOfMonth() == 1 && fim.getDayOfMonth() == fim.lengthOfMonth();
        LocalDate fimAnterior = inicio.minusDays(1);
        LocalDate inicioAnterior = mesesCheios
                ? inicio.minusMonths(ChronoUnit.MONTHS.between(inicio, fim.plusDays(1)))
                : inicio.minusDays(ChronoUnit.DAYS.between(inicio, fim) + 1);

        Map<Long, Object[]> atual = somas(empresaId, inicio, fim, centroCustoId);
        Map<Long, Object[]> anterior = somas(empresaId, inicioAnterior, fimAnterior, centroCustoId);

        List<DreResponse.Linha> receitas = new ArrayList<>();
        List<DreResponse.Linha> despesas = new ArrayList<>();
        // Parte das contas da empresa (filtradas por acesso), nunca das somas.
        for (PlanoConta conta : planoContaRepository.findByEmpresaIdOrderByCodigoAsc(empresaId)) {
            boolean receita = conta.getTipo() == TipoContaContabil.RECEITA;
            if (!receita && conta.getTipo() != TipoContaContabil.DESPESA) {
                continue;
            }
            if (!atual.containsKey(conta.getId()) && !anterior.containsKey(conta.getId())) {
                continue;
            }
            (receita ? receitas : despesas).add(new DreResponse.Linha(conta.getId(), conta.getCodigo(), conta.getNome(),
                    conta.getContaPai() == null ? null : conta.getContaPai().getNome(),
                    valor(atual.get(conta.getId()), receita), valor(anterior.get(conta.getId()), receita)));
        }

        BigDecimal totalReceitas = total(receitas, DreResponse.Linha::valor);
        BigDecimal totalReceitasAnterior = total(receitas, DreResponse.Linha::valorAnterior);
        BigDecimal totalDespesas = total(despesas, DreResponse.Linha::valor);
        BigDecimal totalDespesasAnterior = total(despesas, DreResponse.Linha::valorAnterior);
        return new DreResponse(inicioAnterior, fimAnterior, receitas, despesas,
                totalReceitas, totalReceitasAnterior, totalDespesas, totalDespesasAnterior,
                totalReceitas.subtract(totalDespesas), totalReceitasAnterior.subtract(totalDespesasAnterior));
    }

    private Map<Long, Object[]> somas(Long empresaId, LocalDate inicio, LocalDate fim, Long centroCustoId) {
        List<Object[]> somas = centroCustoId == null
                ? partidaContabilRepository.somarDebitoCredito(empresaId, inicio, fim)
                : partidaContabilRepository.somarDebitoCreditoPorCentro(empresaId, inicio, fim, centroCustoId);
        return somas.stream()
                .collect(Collectors.toMap(linha -> (Long) linha[0], Function.identity()));
    }

    static BigDecimal valor(Object[] soma, boolean receita) {
        if (soma == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal debito = (BigDecimal) soma[1];
        BigDecimal credito = (BigDecimal) soma[2];
        return receita ? credito.subtract(debito) : debito.subtract(credito);
    }

    private static BigDecimal total(List<DreResponse.Linha> linhas, Function<DreResponse.Linha, BigDecimal> campo) {
        return linhas.stream().map(campo).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
