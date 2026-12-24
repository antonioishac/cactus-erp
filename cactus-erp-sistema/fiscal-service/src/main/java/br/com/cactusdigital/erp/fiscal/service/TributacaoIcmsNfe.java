package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.TributacaoResolvidaDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * ICMS de um item da NF-e a partir da regra resolvida no motor tributário (grupo × operação × UF de destino): CST
 * 00/10/20/40/41/50/70, CSOSN 101/102/103/201/202/203/300/400, DIFAL ({@code ICMSUFDest}) para não contribuinte
 * interestadual. Componente puro. <b>Nenhuma alíquota é presumida</b>: dado ausente ou combinação não modelada
 * (CST 30/51/90, CST 60 interestadual, CSOSN 900, ST por pauta) vira 422.
 * <p>
 * Base do item: {@code valorTotal} (líquido de desconto); o ERP não emite frete, seguro nem IPI na NF-e de venda.
 * Fórmulas: ST {@code vBCST = base × (1 + MVA) × %baseST}, {@code vICMSST = vBCST × alíquota ST − ICMS próprio};
 * DIFAL em base única (LC 190/2022), 100% para o destino (EC 87/2015, desde 2019).
 */
@Component
public class TributacaoIcmsNfe {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final Set<BigDecimal> ALIQUOTAS_INTERESTADUAIS =
            Set.of(new BigDecimal("4.00"), new BigDecimal("7.00"), new BigDecimal("12.00"));
    private static final Set<String> CST_SEM_DESTAQUE = Set.of("40", "41", "50");
    private static final Set<String> CSOSN_SEM_CALCULO = Set.of("102", "103", "300", "400");
    private static final Set<String> CSOSN_ST = Set.of("201", "202", "203");

    /**
     * @param crt                 CRT do emitente (1 e 4: Simples/MEI, usam CSOSN e não recolhem DIFAL — STF ADI 5464)
     * @param percentualCreditoSn pCredSN da configuração fiscal da empresa (CSOSN 101/201)
     */
    public record Contexto(boolean interestadual, boolean naoContribuinte, String crt, BigDecimal percentualCreditoSn) {
        boolean simples() {
            return "1".equals(crt) || "4".equals(crt);
        }
    }

    /** CST/CSOSN do "resolvido padrão" que só podem ser emitidos com a regra completa do motor. */
    public static boolean exigeRegraCompleta(String cst, String csosn) {
        if (csosn != null) {
            return "101".equals(csosn) || CSOSN_ST.contains(csosn);
        }
        return "10".equals(cst) || "20".equals(cst) || "70".equals(cst);
    }

    public void aplicar(NotaFiscalEletronicaItem item, Contexto contexto, TributacaoResolvidaDTO regra) {
        String cfop = regra.cfopCodigo() == null ? null : String.valueOf(regra.cfopCodigo());
        String digito = contexto.interestadual() ? "6" : "5";
        if (cfop == null || !cfop.startsWith(digito)) {
            throw falta(item, "a operação fiscal configurada precisa ter CFOP " + digito + "xxx (atual: " + cfop + ")");
        }
        TributacaoResolvidaDTO.Icms icms = regra.icms();
        if (icms == null) {
            throw falta(item, "sem regra de ICMS para a UF de destino");
        }
        item.setCfop(cfop);
        item.setCstIcms(null);
        item.setCsosn(null);
        item.setAliquotaIcms(null);
        item.setValorBaseIcms(null);
        item.setValorIcms(null);
        if (contexto.simples()) {
            simples(item, contexto, icms);
        } else {
            normal(item, contexto, icms);
        }
    }

    private void normal(NotaFiscalEletronicaItem item, Contexto contexto, TributacaoResolvidaDTO.Icms icms) {
        String cst = semPrefixo(icms.cstIcms(), "CST_");
        if (cst == null) {
            throw falta(item, "regra sem CST de ICMS (emitente do Regime Normal)");
        }
        item.setCstIcms(cst);
        boolean st = "10".equals(cst) || "70".equals(cst);
        boolean difal = contexto.interestadual() && contexto.naoContribuinte();
        if (CST_SEM_DESTAQUE.contains(cst) || ("60".equals(cst) && !contexto.interestadual())) {
            return;
        }
        if (!"00".equals(cst) && !"20".equals(cst) && !st) {
            throw naoSuportada(item, "CST de ICMS " + cst);
        }
        if (difal && !"00".equals(cst)) {
            throw naoSuportada(item, "CST de ICMS " + cst + " em venda interestadual a não contribuinte (ST ou DIFAL com benefício)");
        }
        BigDecimal aliquota = aliquotaPropria(item, contexto, icms);
        BigDecimal base = dois(item.getValorTotal());
        if ("20".equals(cst) || "70".equals(cst)) {
            BigDecimal percentualBase = icms.porcentoBaseCalculo();
            if (percentualBase == null || percentualBase.signum() <= 0 || percentualBase.compareTo(CEM) >= 0) {
                throw falta(item, "CST " + cst + " exige o % da base de cálculo entre 0 e 100");
            }
            item.setPercentualReducaoBc(CEM.subtract(percentualBase));
            base = percentual(base, percentualBase);
        }
        item.setAliquotaIcms(aliquota);
        item.setValorBaseIcms(base);
        item.setValorIcms(percentual(base, aliquota));
        if (st) {
            substituicao(item, icms, item.getValorIcms());
        }
        if (difal) {
            difal(item, icms, aliquota);
        }
    }

    private void simples(NotaFiscalEletronicaItem item, Contexto contexto, TributacaoResolvidaDTO.Icms icms) {
        String csosn = semPrefixo(icms.csosn(), "CSOSN_");
        if (csosn == null) {
            throw falta(item, "regra sem CSOSN (emitente do Simples Nacional)");
        }
        item.setCsosn(csosn);
        if (CSOSN_SEM_CALCULO.contains(csosn) || ("500".equals(csosn) && !contexto.interestadual())) {
            return;
        }
        if (!"101".equals(csosn) && !CSOSN_ST.contains(csosn)) {
            throw naoSuportada(item, "CSOSN " + csosn);
        }
        if (CSOSN_ST.contains(csosn) && contexto.interestadual() && contexto.naoContribuinte()) {
            throw naoSuportada(item, "ICMS-ST em venda interestadual a não contribuinte");
        }
        if ("101".equals(csosn) || "201".equals(csosn)) {
            BigDecimal credito = contexto.percentualCreditoSn();
            if (credito == null || credito.signum() <= 0) {
                throw falta(item, "CSOSN " + csosn + " exige o percentual de crédito do Simples na configuração fiscal da empresa");
            }
            item.setPercentualCreditoSn(credito);
            item.setValorCreditoSn(percentual(dois(item.getValorTotal()), credito));
        }
        if (CSOSN_ST.contains(csosn)) {
            // Deduz o ICMS da operação própria pela alíquota da regra, sem destacá-lo.
            substituicao(item, icms, percentual(dois(item.getValorTotal()), aliquotaPropria(item, contexto, icms)));
        }
    }

    private BigDecimal aliquotaPropria(NotaFiscalEletronicaItem item, Contexto contexto, TributacaoResolvidaDTO.Icms icms) {
        BigDecimal aliquota = icms.aliquota();
        if (aliquota == null || aliquota.signum() <= 0) {
            throw falta(item, "sem alíquota de ICMS na regra da UF de destino");
        }
        if (contexto.interestadual() && !ALIQUOTAS_INTERESTADUAIS.contains(dois(aliquota))) {
            throw falta(item, "alíquota interestadual deve ser 4, 7 ou 12% (cadastrada: "
                    + aliquota.stripTrailingZeros().toPlainString() + "%)");
        }
        return aliquota;
    }

    private void substituicao(NotaFiscalEletronicaItem item, TributacaoResolvidaDTO.Icms icms, BigDecimal icmsProprio) {
        if (!"MARGEM_VALOR_AGREGADO".equals(icms.modalidadeBaseCalculoSt())) {
            throw naoSuportada(item, "ICMS-ST sem ser por margem de valor agregado (MVA)");
        }
        if (icms.mva() == null || icms.aliquotaIcmsSt() == null || icms.aliquotaIcmsSt().signum() <= 0) {
            throw falta(item, "ICMS-ST exige MVA e alíquota de ICMS-ST na regra da UF de destino");
        }
        if (item.getCest() == null || item.getCest().isBlank()) {
            throw falta(item, "ICMS-ST exige o CEST no produto");
        }
        BigDecimal percentualBase = icms.porcentoBaseCalculoSt();
        boolean reduzida = percentualBase != null && percentualBase.signum() > 0 && percentualBase.compareTo(CEM) < 0;
        BigDecimal base = dois(item.getValorTotal()).multiply(CEM.add(icms.mva()))
                .multiply(reduzida ? percentualBase : CEM)
                .divide(CEM.multiply(CEM), 2, RoundingMode.HALF_UP);
        item.setMva(icms.mva());
        item.setPercentualReducaoBcSt(reduzida ? CEM.subtract(percentualBase) : null);
        item.setAliquotaSt(icms.aliquotaIcmsSt());
        item.setValorBaseSt(base);
        item.setValorSt(percentual(base, icms.aliquotaIcmsSt()).subtract(icmsProprio).max(BigDecimal.ZERO));
    }

    private void difal(NotaFiscalEletronicaItem item, TributacaoResolvidaDTO.Icms icms, BigDecimal interestadual) {
        BigDecimal interna = icms.aliquotaInternaDestino();
        if (interna == null || interna.signum() <= 0) {
            throw falta(item, "DIFAL exige a alíquota interna da UF de destino na regra de ICMS");
        }
        BigDecimal base = dois(item.getValorTotal());
        item.setValorBaseUfDestino(base);
        item.setAliquotaUfDestino(interna);
        item.setAliquotaInterestadual(interestadual);
        item.setValorIcmsUfDestino(percentual(base, interna.subtract(interestadual).max(BigDecimal.ZERO)));
        BigDecimal fcp = icms.percentualFcpDestino();
        if (fcp != null && fcp.signum() > 0) {
            item.setPercentualFcpDestino(fcp);
            item.setValorFcpDestino(percentual(base, fcp));
        }
    }

    private static BigDecimal percentual(BigDecimal base, BigDecimal percentual) {
        return base.multiply(percentual).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal dois(BigDecimal valor) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(2, RoundingMode.HALF_UP);
    }

    private static String semPrefixo(String valor, String prefixo) {
        return valor == null || !valor.startsWith(prefixo) ? valor : valor.substring(prefixo.length());
    }

    private static BusinessException falta(NotaFiscalEletronicaItem item, String motivo) {
        return new BusinessException(FiscalErrorCode.TRIBUTACAO_NAO_CONFIGURADA,
                "Item " + item.getNumeroItem() + " (produto #" + item.getProdutoId() + "): " + motivo);
    }

    private static BusinessException naoSuportada(NotaFiscalEletronicaItem item, String motivo) {
        return new BusinessException(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA,
                "Item " + item.getNumeroItem() + " (produto #" + item.getProdutoId() + "): " + motivo + " ainda não é emitido pelo ERP");
    }
}
