package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.sefaz.SimplesNacionalProperties;
import br.com.cactusdigital.erp.fiscal.sefaz.SimplesNacionalProperties.Vigencia;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Campos do Simples Nacional na NF-e (NT 2026.005 v1.01, tabela do item 2.3):
 * <ul>
 *   <li>CRT 1 sem regime regular: {@code cAtivSN}, CST/cClassTrib e {@code gTribSN} (IBS e CBS), sem {@code gIBSCBS}.</li>
 *   <li>CRT 2 sem regime regular: {@code cAtivSN}, {@code gIBSCBS} com CBS zerada e {@code gTribSN} só com CBS.</li>
 *   <li>Regime regular (CRT 1 ou 2): {@code cAtivSN} e {@code gIBSCBS} como no Regime Normal, sem {@code gTribSN}.</li>
 * </ul>
 * MEI (CRT 4) não leva nada; CRT 3 com opção pendente ({@code tpRegimeIBSCBS} 2 a 4) não é emitido.
 * <p>A NT não define a base do {@code gTribSN} nem há regra de validação para ela: usa a receita bruta do item
 * ({@code vProd − vDesc + vFrete}), a confirmar com o contador.
 */
@Component
@RequiredArgsConstructor
public class SimplesNacionalIbsCbs {

    private static final Set<String> CRT_SIMPLES = Set.of("1", "2");
    private static final Set<String> CODIGOS = Set.of("01", "02", "03", "04", "90");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final SimplesNacionalProperties propriedades;

    public boolean ativo(String crt, LocalDate emissao) {
        return propriedades.habilitado() && crt != null && CRT_SIMPLES.contains(crt) && !emissao.isBefore(propriedades.inicio());
    }

    /** O item também precisa do cálculo do Regime Normal ({@code gIBSCBS}): regime regular ou sublimite excedido. */
    public boolean calculaGrupoRegular(String crt, LocalDate emissao) {
        return ativo(crt, emissao) && (propriedades.regimeRegular() || "2".equals(crt));
    }

    /** Recusa (422) configuração incompleta antes de reservar o número da NF-e. */
    public void verificar(String crt, LocalDate emissao, Iterable<String> ncms) {
        if (!ativo(crt, emissao)) {
            return;
        }
        ncms.forEach(this::codigoAtividade);
        if (!propriedades.regimeRegular()) {
            Vigencia vigencia = vigencia(emissao);
            exigir(vigencia.percentualCbs(), "CBS", emissao);
            if ("1".equals(crt)) {
                exigir(vigencia.percentualIbs(), "IBS", emissao);
            }
        }
    }

    /** Apaga o que uma composição anterior gravou (a configuração pode ter mudado até a emissão). */
    public void limpar(NotaFiscalEletronicaItem item) {
        item.setCodigoAtividadeSn(null);
        item.setAliquotaIbsSn(null);
        item.setValorIbsSn(null);
        item.setAliquotaCbsSn(null);
        item.setValorCbsSn(null);
    }

    /** No regime regular (ou CRT 2) o item já deve ter passado por {@code CalculadoraIbsCbs}. */
    public void aplicar(NotaFiscalEletronicaItem item, ClassificacaoIbsCbsDTO classificacao, String crt, LocalDate emissao) {
        limpar(item);
        if (!ativo(crt, emissao)) {
            return;
        }
        item.setCodigoAtividadeSn(codigoAtividade(item.getNcm()));
        item.setCstIbsCbs(classificacao.cst());
        item.setClassificacaoIbsCbs(classificacao.codigo());
        if (propriedades.regimeRegular()) {
            return;
        }
        if ("2".equals(crt) && item.getValorBaseIbsCbs() != null) {
            zerarCbs(item);
        }
        if (!classificacao.exigeGrupoTributacao()) {
            return;
        }
        Vigencia vigencia = vigencia(emissao);
        BigDecimal base = dois(item.getValorTotal()).add(dois(item.getValorFrete()));
        if ("1".equals(crt)) {
            BigDecimal aliquota = exigir(vigencia.percentualIbs(), "IBS", emissao);
            item.setAliquotaIbsSn(aliquota);
            item.setValorIbsSn(valor(base, aliquota));
        }
        BigDecimal aliquota = exigir(vigencia.percentualCbs(), "CBS", emissao);
        item.setAliquotaCbsSn(aliquota);
        item.setValorCbsSn(valor(base, aliquota));
    }

    String codigoAtividade(String ncm) {
        String codigo = propriedades.codigoAtividadePorNcm().entrySet().stream()
                .filter(e -> ncm != null && ncm.startsWith(e.getKey()))
                .max(Comparator.comparingInt(e -> e.getKey().length()))
                .map(Map.Entry::getValue)
                .orElse(propriedades.codigoAtividade());
        if (codigo == null || !CODIGOS.contains(codigo.trim())) {
            throw falta("o código de atividade (cAtivSN: 01, 02, 03, 04 ou 90) do NCM " + ncm
                    + " (codigo-atividade ou codigo-atividade-por-ncm)");
        }
        return codigo.trim();
    }

    private Vigencia vigencia(LocalDate emissao) {
        return propriedades.aliquotas().stream()
                .filter(v -> v.inicio() != null && !v.inicio().isAfter(emissao))
                .max(Comparator.comparing(Vigencia::inicio))
                .orElseThrow(() -> falta("alíquotas efetivas vigentes em " + emissao + " (aliquotas)"));
    }

    private static BigDecimal exigir(BigDecimal percentual, String tributo, LocalDate emissao) {
        if (percentual == null || percentual.signum() < 0 || percentual.compareTo(CEM) > 0) {
            throw falta("a alíquota efetiva do " + tributo + " vigente em " + emissao);
        }
        return percentual.setScale(4, RoundingMode.HALF_UP);
    }

    private static BusinessException falta(String oQue) {
        return new BusinessException(FiscalErrorCode.SIMPLES_NACIONAL_IBS_CBS_SEM_CONFIGURACAO,
                "Simples Nacional: falta configurar " + oQue + " em cactus.fiscal.ibs-cbs.simples-nacional. "
                        + "Os valores são os informados pelo contador.");
    }

    /** NT 2026.005, CRT 2 sem regime regular: gCBS com alíquota zerada (a CBS vai no gTribSN). */
    private static void zerarCbs(NotaFiscalEletronicaItem item) {
        BigDecimal zero = BigDecimal.ZERO.setScale(4);
        item.setAliquotaCbs(zero);
        item.setPercentualReducaoCbs(null);
        item.setAliquotaEfetivaCbs(zero);
        item.setValorCbs(BigDecimal.ZERO.setScale(2));
        if (item.getValorDiferimentoCbs() != null) {
            item.setValorDiferimentoCbs(BigDecimal.ZERO.setScale(2));
        }
    }

    private static BigDecimal dois(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2) : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal valor(BigDecimal base, BigDecimal aliquota) {
        return base.multiply(aliquota).divide(CEM, 2, RoundingMode.HALF_UP);
    }
}
