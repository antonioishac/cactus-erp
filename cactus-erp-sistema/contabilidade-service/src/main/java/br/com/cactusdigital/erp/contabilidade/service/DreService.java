package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.contabilidade.dto.DreResponse;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.entity.TipoContaContabil;
import br.com.cactusdigital.erp.contabilidade.repository.PartidaContabilRepository;
import br.com.cactusdigital.erp.contabilidade.repository.PlanoContaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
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

    @Transactional(readOnly = true)
    public DreResponse gerar(Long empresaId, LocalDate inicio, LocalDate fim) {
        boolean mesesCheios = inicio.getDayOfMonth() == 1 && fim.getDayOfMonth() == fim.lengthOfMonth();
        LocalDate fimAnterior = inicio.minusDays(1);
        LocalDate inicioAnterior = mesesCheios
                ? inicio.minusMonths(ChronoUnit.MONTHS.between(inicio, fim.plusDays(1)))
                : inicio.minusDays(ChronoUnit.DAYS.between(inicio, fim) + 1);

        Map<Long, Object[]> atual = somas(empresaId, inicio, fim);
        Map<Long, Object[]> anterior = somas(empresaId, inicioAnterior, fimAnterior);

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

    private Map<Long, Object[]> somas(Long empresaId, LocalDate inicio, LocalDate fim) {
        return partidaContabilRepository.somarDebitoCredito(empresaId, inicio, fim).stream()
                .collect(Collectors.toMap(linha -> (Long) linha[0], Function.identity()));
    }

    private static BigDecimal valor(Object[] soma, boolean receita) {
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
