package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.contabilidade.dto.ContabilizarEventoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.PartidaContabilRequest;
import br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida;
import br.com.cactusdigital.erp.contabilidade.entity.RegraContabilizacaoPartida;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import br.com.cactusdigital.erp.contabilidade.exception.ContabilidadeErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Regras puras de partidas com rateio (sem I/O): valida a estrutura da regra na criação/edição
 * e calcula as partidas do lançamento a partir dos componentes do valor do evento.
 *
 * <p>Rateio: cada grupo (tipo + base de valor) soma 100%; o valor do grupo é dividido por percentual
 * em 2 casas e a diferença de centavos vai para a última partida do grupo, então cada grupo soma
 * exatamente a sua base. A partida dobrada da regra é provada algebricamente (coeficientes de
 * {@link BaseValorPartida}): débitos e créditos precisam cobrir os mesmos componentes.
 */
@Component
public class RateioPartidasCalculator {

    private static final int ESCALA = 2;
    private static final BigDecimal CEM = new BigDecimal("100");

    /** Valida a estrutura da regra: lados, percentuais por grupo e fechamento da partida dobrada. */
    public void validarRegra(List<RegraContabilizacaoPartida> partidas) {
        boolean temDebito = partidas.stream().anyMatch(p -> p.getTipoPartida() == TipoPartida.DEBITO);
        boolean temCredito = partidas.stream().anyMatch(p -> p.getTipoPartida() == TipoPartida.CREDITO);
        if (!temDebito || !temCredito) {
            throw new BusinessException(ContabilidadeErrorCode.REGRA_PARTIDAS_SEM_DEBITO_OU_CREDITO);
        }

        Map<String, BigDecimal> somaPorGrupo = new LinkedHashMap<>();
        for (RegraContabilizacaoPartida p : partidas) {
            somaPorGrupo.merge(p.getTipoPartida() + "/" + p.getBaseValor(), p.getPercentual(), BigDecimal::add);
        }
        somaPorGrupo.forEach((grupo, soma) -> {
            if (soma.compareTo(CEM) != 0) {
                throw new BusinessException(ContabilidadeErrorCode.REGRA_RATEIO_PERCENTUAL_INVALIDO,
                        "Grupo %s soma %s%% (esperado 100%%)".formatted(grupo, soma.stripTrailingZeros().toPlainString()));
            }
        });

        // Cada grupo equivale a 1 x sua base: débito e crédito precisam resultar na mesma combinação
        // linear de (principal, juros, multa, desconto) para fechar qualquer evento.
        int[] debitos = somarCoeficientes(partidas, TipoPartida.DEBITO);
        int[] creditos = somarCoeficientes(partidas, TipoPartida.CREDITO);
        if (!java.util.Arrays.equals(debitos, creditos)) {
            throw new BusinessException(ContabilidadeErrorCode.REGRA_PARTIDA_DOBRADA_DIVERGENTE);
        }
    }

    /** Gera as partidas do lançamento (valores > 0) para os componentes do evento. */
    public List<PartidaContabilRequest> ratear(List<RegraContabilizacaoPartida> partidasRegra, ContabilizarEventoRequest evento) {
        Map<BaseValorPartida, BigDecimal> bases = calcularBases(evento);

        Map<String, List<RegraContabilizacaoPartida>> grupos = new LinkedHashMap<>();
        partidasRegra.stream()
                .sorted(Comparator.comparingInt(RegraContabilizacaoPartida::getOrdem))
                .forEach(p -> grupos.computeIfAbsent(p.getTipoPartida() + "/" + p.getBaseValor(), k -> new ArrayList<>()).add(p));

        List<PartidaContabilRequest> resultado = new ArrayList<>();
        for (List<RegraContabilizacaoPartida> grupo : grupos.values()) {
            BigDecimal base = bases.get(grupo.get(0).getBaseValor());
            if (base.signum() <= 0) {
                continue; // componente ausente neste evento (ex.: sem juros): nada a lançar
            }
            BigDecimal acumulado = BigDecimal.ZERO;
            for (int i = 0; i < grupo.size(); i++) {
                RegraContabilizacaoPartida p = grupo.get(i);
                boolean ultima = i == grupo.size() - 1;
                BigDecimal valor = ultima ? base.subtract(acumulado)
                        : base.multiply(p.getPercentual()).divide(CEM, ESCALA, RoundingMode.HALF_UP);
                acumulado = acumulado.add(valor);
                if (valor.signum() > 0) {
                    resultado.add(new PartidaContabilRequest(p.getConta().getId(),
                            p.getCentroCusto() == null ? null : p.getCentroCusto().getId(), p.getTipoPartida(), valor, null));
                }
            }
        }
        return resultado;
    }

    /** Componentes do evento em 2 casas; principal ausente é derivado de valor - juros - multa + desconto. */
    Map<BaseValorPartida, BigDecimal> calcularBases(ContabilizarEventoRequest evento) {
        BigDecimal total = evento.valor().setScale(ESCALA, RoundingMode.HALF_UP);
        BigDecimal juros = escala(evento.juros());
        BigDecimal multa = escala(evento.multa());
        BigDecimal desconto = escala(evento.desconto());
        BigDecimal principal = evento.principal() == null
                ? total.subtract(juros).subtract(multa).add(desconto)
                : escala(evento.principal());
        if (principal.signum() < 0 || principal.add(juros).add(multa).subtract(desconto).compareTo(total) != 0) {
            throw new BusinessException(ContabilidadeErrorCode.EVENTO_COMPONENTES_INCONSISTENTES);
        }
        Map<BaseValorPartida, BigDecimal> bases = new EnumMap<>(BaseValorPartida.class);
        bases.put(BaseValorPartida.TOTAL, total);
        bases.put(BaseValorPartida.PRINCIPAL, principal);
        bases.put(BaseValorPartida.JUROS, juros);
        bases.put(BaseValorPartida.MULTA, multa);
        bases.put(BaseValorPartida.DESCONTO, desconto);
        return bases;
    }

    private static BigDecimal escala(BigDecimal valor) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(ESCALA, RoundingMode.HALF_UP);
    }

    private static int[] somarCoeficientes(List<RegraContabilizacaoPartida> partidas, TipoPartida tipo) {
        int[] soma = new int[4];
        partidas.stream()
                .filter(p -> p.getTipoPartida() == tipo)
                .map(RegraContabilizacaoPartida::getBaseValor)
                .distinct()
                .forEach(base -> {
                    int[] c = base.coeficientes();
                    for (int i = 0; i < soma.length; i++) {
                        soma[i] += c[i];
                    }
                });
        return soma;
    }
}
