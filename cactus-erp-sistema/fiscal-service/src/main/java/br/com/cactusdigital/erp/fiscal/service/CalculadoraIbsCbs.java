package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Cálculo do IBS/CBS do item e dos totais da NF-e, conforme a NT 2025.002-RTC (v1.50, auditada contra a v1.61):
 * <ul>
 *   <li><b>Base (UB16-10)</b>: {@code vProd − vDesc − vPIS − vCOFINS − vICMS − vICMSUFDest − vFCPUFDest}
 *       ({@code valorTotal} do item já é líquido do desconto). Frete, seguro, outras, II, FCP interno, monofásico,
 *       ISSQN e IS não existem na NF-e que o ERP emite hoje, então valem zero.</li>
 *   <li><b>Valores (UB35-10, UB54-10, UB67-10)</b>: {@code vBC × alíquota / 100}; com redução de alíquota,
 *       usa a alíquota efetiva {@code pAliqEfet = alíquota × (1 − pRedAliq/100)}, 4 casas (observação da
 *       NT). Sem devolução de tributo nesta fase ({@code vDevTrib} = 0).</li>
 *   <li><b>vIBS (UB54a-10)</b>: {@code vIBSUF + vIBSMun} (sem crédito presumido nesta fase).</li>
 *   <li><b>Diferimento (CST 510/515; UB23-10/UB42-10/UB61-10)</b>: {@code vDif = vBC × alíquota efetiva × pDif/100} e
 *       {@code vIBSUF = vBC × alíquota efetiva/100 − vDif} (idem município e CBS); {@code pDif} vem de {@link ExtensoesIbsCbs}.</li>
 *   <li><b>Tributação regular (ind_gTribRegular=1; UB26-20/UB56-10 exceção 1 e UB72-10)</b>: as alíquotas do grupo
 *       principal são zero (e os valores também); {@code gTribRegular} leva a classificação "regular" de
 *       {@link ExtensoesIbsCbs} com {@code vTribReg = vBC × pAliqEfetReg/100}, onde {@code pAliqEfetReg} é a alíquota da
 *       classificação regular (já com a redução dela, se houver).</li>
 * </ul>
 * <b>Arredondamento</b>: o INI manda os valores do item com 6 casas e o ACBr arredonda para 2 no XML; a
 * SEFAZ valida a base com os valores DO XML (tolerância de 0,01). Por isso cada termo da base é arredondado
 * a 2 casas antes de somar — exatamente o que vai aparecer na nota.
 *
 * <p>Classificação sem grupo de tributação (isenção/imunidade, {@code exigeGrupoTributacao=false}): o item
 * leva só CST e cClassTrib, sem valores. Componente puro (sem I/O): testado sem Spring. Que classificações podem
 * chegar aqui é decidido por {@link RegrasEmissaoIbsCbs}.
 */
@Component
public class CalculadoraIbsCbs {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    public void calcularItem(NotaFiscalEletronicaItem item, ClassificacaoIbsCbsDTO classificacao, AliquotaIbsCbsDTO aliquotas) {
        calcularItem(item, classificacao, aliquotas, ExtensoesIbsCbs.NENHUMA);
    }

    public void calcularItem(NotaFiscalEletronicaItem item, ClassificacaoIbsCbsDTO classificacao, AliquotaIbsCbsDTO aliquotas,
            ExtensoesIbsCbs extensoes) {
        item.setCstIbsCbs(classificacao.cst());
        item.setClassificacaoIbsCbs(classificacao.codigo());
        limparExtensoes(item);
        if (!classificacao.exigeGrupoTributacao()) {
            limparValores(item);
            return;
        }
        boolean regular = classificacao.tributacaoRegular();
        boolean diferido = RegrasEmissaoIbsCbs.CST_DIFERIMENTO.contains(classificacao.cst());
        if (regular && extensoes.classificacaoRegular() == null) {
            throw naoSuportada(classificacao, "exige a classificação regular do gTribRegular (cactus.fiscal.ibs-cbs.classificacao-regular)");
        }
        if (diferido && (extensoes.percentualDiferimento() == null || extensoes.percentualDiferimento().signum() <= 0)) {
            throw naoSuportada(classificacao, "exige o percentual de diferimento (cactus.fiscal.ibs-cbs.percentual-diferimento)");
        }

        BigDecimal base = dois(item.baseOperacao()).subtract(dois(item.getValorPis()))
                .subtract(dois(item.getValorCofins())).subtract(dois(item.getValorIcms()))
                .subtract(dois(item.getValorIcmsUfDestino())).subtract(dois(item.getValorFcpDestino())).max(BigDecimal.ZERO);
        BigDecimal reducaoIbs = classificacao.reducaoAliquota() ? nulo(classificacao.percentualReducaoIbs()) : null;
        BigDecimal reducaoCbs = classificacao.reducaoAliquota() ? nulo(classificacao.percentualReducaoCbs()) : null;

        // Tributação regular: o grupo principal vai com alíquota zero; o que seria devido vai em gTribRegular.
        BigDecimal nominalUf = regular ? BigDecimal.ZERO : aliquotas.aliquotaIbsUf();
        BigDecimal nominalMun = regular ? BigDecimal.ZERO : aliquotas.aliquotaIbsMunicipio();
        BigDecimal nominalCbs = regular ? BigDecimal.ZERO : aliquotas.aliquotaCbs();

        BigDecimal efetivaUf = efetiva(nominalUf, reducaoIbs);
        BigDecimal efetivaMun = efetiva(nominalMun, reducaoIbs);
        BigDecimal efetivaCbs = efetiva(nominalCbs, reducaoCbs);
        BigDecimal difUf = BigDecimal.ZERO.setScale(2);
        BigDecimal difMun = BigDecimal.ZERO.setScale(2);
        BigDecimal difCbs = BigDecimal.ZERO.setScale(2);
        if (diferido) {
            BigDecimal pDif = extensoes.percentualDiferimento();
            difUf = diferimento(base, efetivaUf, pDif);
            difMun = diferimento(base, efetivaMun, pDif);
            difCbs = diferimento(base, efetivaCbs, pDif);
            item.setPercentualDiferimento(quatro(pDif));
            item.setValorDiferimentoIbsUf(difUf);
            item.setValorDiferimentoIbsMunicipio(difMun);
            item.setValorDiferimentoCbs(difCbs);
        }
        BigDecimal valorUf = valor(base, efetivaUf).subtract(difUf);
        BigDecimal valorMun = valor(base, efetivaMun).subtract(difMun);

        item.setValorBaseIbsCbs(base);
        item.setAliquotaIbsUf(quatro(nominalUf));
        item.setPercentualReducaoIbs(reducaoIbs != null ? quatro(reducaoIbs) : null);
        item.setAliquotaEfetivaIbsUf(efetivaUf);
        item.setValorIbsUf(valorUf);
        item.setAliquotaIbsMunicipio(quatro(nominalMun));
        item.setAliquotaEfetivaIbsMunicipio(efetivaMun);
        item.setValorIbsMunicipio(valorMun);
        item.setValorIbs(valorUf.add(valorMun));
        item.setAliquotaCbs(quatro(nominalCbs));
        item.setPercentualReducaoCbs(reducaoCbs != null ? quatro(reducaoCbs) : null);
        item.setAliquotaEfetivaCbs(efetivaCbs);
        item.setValorCbs(valor(base, efetivaCbs).subtract(difCbs));
        if (regular) {
            calcularTributacaoRegular(item, base, aliquotas, extensoes.classificacaoRegular());
        }
    }

    /** Item do Simples sem regime regular: nenhum valor de {@code gIBSCBS}. */
    void limparCalculo(NotaFiscalEletronicaItem item) {
        limparExtensoes(item);
        limparValores(item);
    }

    /** Totais W03 = soma dos itens (regras W34/W35...). Nota sem nenhum item classificado fica com totais nulos. */
    public void totalizar(NotaFiscalEletronica nota) {
        boolean temIbsCbs = nota.getItens().stream().anyMatch(i -> i.getCstIbsCbs() != null);
        nota.setValorBaseIbsCbs(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorBaseIbsCbs) : null);
        nota.setValorIbsUf(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorIbsUf) : null);
        nota.setValorIbsMunicipio(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorIbsMunicipio) : null);
        nota.setValorIbs(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorIbs) : null);
        nota.setValorCbs(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorCbs) : null);
        nota.setValorDiferimentoIbsUf(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorDiferimentoIbsUf) : null);
        nota.setValorDiferimentoIbsMunicipio(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorDiferimentoIbsMunicipio) : null);
        nota.setValorDiferimentoCbs(temIbsCbs ? somar(nota, NotaFiscalEletronicaItem::getValorDiferimentoCbs) : null);
    }

    /** gTribRegular (UB68-UB72d): o tributo que seria devido pela classificação regular, sem a suspensão/condição. */
    private static void calcularTributacaoRegular(NotaFiscalEletronicaItem item, BigDecimal base, AliquotaIbsCbsDTO aliquotas,
            ClassificacaoIbsCbsDTO regular) {
        BigDecimal reducaoIbs = regular.reducaoAliquota() ? nulo(regular.percentualReducaoIbs()) : null;
        BigDecimal reducaoCbs = regular.reducaoAliquota() ? nulo(regular.percentualReducaoCbs()) : null;
        BigDecimal efetivaUf = efetiva(aliquotas.aliquotaIbsUf(), reducaoIbs);
        BigDecimal efetivaMun = efetiva(aliquotas.aliquotaIbsMunicipio(), reducaoIbs);
        BigDecimal efetivaCbs = efetiva(aliquotas.aliquotaCbs(), reducaoCbs);
        item.setCstRegularIbsCbs(regular.cst());
        item.setClassificacaoRegularIbsCbs(regular.codigo());
        item.setAliquotaEfetivaRegIbsUf(efetivaUf);
        item.setValorTributoRegIbsUf(valor(base, efetivaUf));
        item.setAliquotaEfetivaRegIbsMunicipio(efetivaMun);
        item.setValorTributoRegIbsMunicipio(valor(base, efetivaMun));
        item.setAliquotaEfetivaRegCbs(efetivaCbs);
        item.setValorTributoRegCbs(valor(base, efetivaCbs));
    }

    private static BusinessException naoSuportada(ClassificacaoIbsCbsDTO classificacao, String motivo) {
        return new BusinessException(FiscalErrorCode.CLASSIFICACAO_IBS_CBS_NAO_SUPORTADA, "cClassTrib " + classificacao.codigo() + ": " + motivo);
    }

    /** vDif = vBC × pAliqEfet/100 × pDif/100 (UB23-10 e equivalentes), a 2 casas. */
    private static BigDecimal diferimento(BigDecimal base, BigDecimal aliquotaEfetiva, BigDecimal percentualDiferimento) {
        return base.multiply(aliquotaEfetiva).multiply(percentualDiferimento).divide(CEM.multiply(CEM), 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal efetiva(BigDecimal aliquota, BigDecimal reducao) {
        if (reducao == null) {
            return quatro(aliquota);
        }
        return aliquota.multiply(BigDecimal.ONE.subtract(reducao.divide(CEM, 10, RoundingMode.HALF_UP))).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal valor(BigDecimal base, BigDecimal aliquota) {
        return base.multiply(aliquota).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal somar(NotaFiscalEletronica nota, java.util.function.Function<NotaFiscalEletronicaItem, BigDecimal> campo) {
        return nota.getItens().stream().map(campo).filter(java.util.Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
    }

    private static void limparExtensoes(NotaFiscalEletronicaItem item) {
        item.setPercentualDiferimento(null);
        item.setValorDiferimentoIbsUf(null);
        item.setValorDiferimentoIbsMunicipio(null);
        item.setValorDiferimentoCbs(null);
        item.setCstRegularIbsCbs(null);
        item.setClassificacaoRegularIbsCbs(null);
        item.setAliquotaEfetivaRegIbsUf(null);
        item.setValorTributoRegIbsUf(null);
        item.setAliquotaEfetivaRegIbsMunicipio(null);
        item.setValorTributoRegIbsMunicipio(null);
        item.setAliquotaEfetivaRegCbs(null);
        item.setValorTributoRegCbs(null);
    }

    private static void limparValores(NotaFiscalEletronicaItem item) {
        item.setValorBaseIbsCbs(null);
        item.setAliquotaIbsUf(null);
        item.setPercentualReducaoIbs(null);
        item.setAliquotaEfetivaIbsUf(null);
        item.setValorIbsUf(null);
        item.setAliquotaIbsMunicipio(null);
        item.setAliquotaEfetivaIbsMunicipio(null);
        item.setValorIbsMunicipio(null);
        item.setValorIbs(null);
        item.setAliquotaCbs(null);
        item.setPercentualReducaoCbs(null);
        item.setAliquotaEfetivaCbs(null);
        item.setValorCbs(null);
    }

    private static BigDecimal dois(BigDecimal v) {
        return v == null ? BigDecimal.ZERO.setScale(2) : v.setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal quatro(BigDecimal v) {
        return v.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal nulo(BigDecimal v) {
        return v == null || v.signum() == 0 ? null : v;
    }
}
