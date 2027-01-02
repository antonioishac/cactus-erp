package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ProdutoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * Tributação por item da NFC-e da Loja para emitente do Regime Normal (CRT 3), a partir do cadastro do produto no ERP
 * (mesmos campos "resolvidos padrão" que a NF-e usa: {@code cstIcmsPadrao}, {@code aliquota*Padrao},
 * {@code cstIbsCbsPadrao}/{@code classificacaoIbsCbsPadrao}). Componente puro (sem I/O), testado sem Spring.
 *
 * <ul>
 *   <li><b>ICMS</b>: CST 00 (tributado, base = valor do item), 40/41 (isento/não tributado) e 60 (ST anterior).
 *       Outros (20 com redução de base, 10/70 com ST, diferimento...) exigem dados que o cadastro ainda não
 *       entrega por item: recusa {@code NFCE_ITEM_TRIBUTACAO_NAO_SUPORTADA}, nunca tributo inventado.</li>
 *   <li><b>PIS/COFINS</b>: o cadastro só guarda a alíquota, não o CST. Regra: alíquota &gt; 0 → CST 01 (base = valor do
 *       item); sem alíquota → CST 49 (outras operações, sem valores). O builder do INI já aceita 01/02/04-09/49/99.</li>
 *   <li><b>IBS/CBS</b>: mesma fórmula da NF-e ({@link CalculadoraIbsCbs}) e do PDV ({@code IbsCbsNfce}): base
 *       {@code vProd − vPIS − vCOFINS − vICMS} (cada termo a 2 casas), valor = base × alíquota / 100. Classificação sem
 *       grupo de tributação leva só CST e cClassTrib.</li>
 * </ul>
 */
@Component
public class TributacaoNfceRegimeNormal {

    static final Set<String> CST_ICMS_SUPORTADOS = Set.of("00", "40", "41", "60");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    /** Preenche ICMS/PIS/COFINS do item com o cadastro do produto; recusa CST de ICMS fora do conjunto suportado. */
    public void aplicarTributosTradicionais(NotaFiscalConsumidorItem item, ProdutoFiscalDTO produto) {
        aplicarTributosTradicionais(item, produto, true);
    }

    /** {@code pisCofins} falso (emissão após o fim do PIS/Cofins, ver {@link VigenciaPisCofins}): item sem PIS/Cofins. */
    public void aplicarTributosTradicionais(NotaFiscalConsumidorItem item, ProdutoFiscalDTO produto, boolean pisCofins) {
        String cstIcms = semPrefixo(produto.cstIcmsPadrao(), "CST_");
        if (cstIcms == null || !CST_ICMS_SUPORTADOS.contains(cstIcms)) {
            throw new BusinessException(FiscalErrorCode.NFCE_ITEM_TRIBUTACAO_NAO_SUPORTADA,
                    "Item " + item.getNumeroItem() + " (produto #" + produto.id() + "): CST de ICMS "
                            + (cstIcms == null ? "não configurado" : cstIcms + " não suportado")
                            + " — suportados: 00, 40, 41 e 60");
        }
        item.setProdutoErpId(produto.id());
        item.setCstIcms(cstIcms);
        if ("00".equals(cstIcms)) {
            BigDecimal aliquota = produto.aliquotaIcmsPadrao();
            if (aliquota == null) {
                throw new BusinessException(FiscalErrorCode.NFCE_ITEM_TRIBUTACAO_NAO_SUPORTADA,
                        "Item " + item.getNumeroItem() + " (produto #" + produto.id() + "): CST 00 sem alíquota de ICMS configurada");
            }
            item.setAliquotaIcms(aliquota);
            item.setValorBaseIcms(item.getValorTotal());
            item.setValorIcms(valor(item.getValorTotal(), aliquota, 6));
        }
        if (!pisCofins) {
            return;
        }
        BigDecimal aliquotaPis = produto.aliquotaPisPadrao();
        if (aliquotaPis != null && aliquotaPis.signum() > 0) {
            item.setCstPis("01");
            item.setAliquotaPis(aliquotaPis);
            item.setValorPis(valor(item.getValorTotal(), aliquotaPis, 6));
        } else {
            item.setCstPis("49");
        }
        BigDecimal aliquotaCofins = produto.aliquotaCofinsPadrao();
        if (aliquotaCofins != null && aliquotaCofins.signum() > 0) {
            item.setCstCofins("01");
            item.setAliquotaCofins(aliquotaCofins);
            item.setValorCofins(valor(item.getValorTotal(), aliquotaCofins, 6));
        } else {
            item.setCstCofins("49");
        }
    }

    /**
     * Calcula o IBS/CBS do item com as alíquotas do ano da emissão. Classificação sem grupo de tributação limpa os
     * valores e fica só com CST/cClassTrib ({@code aliquotas} pode ser nulo apenas nesse caso).
     */
    public void calcularIbsCbs(NotaFiscalConsumidorItem item, ClassificacaoIbsCbsDTO classificacao, AliquotaIbsCbsDTO aliquotas) {
        item.setCstIbsCbs(classificacao.cst());
        item.setClassificacaoIbsCbs(classificacao.codigo());
        if (!classificacao.exigeGrupoTributacao()) {
            limparValoresIbsCbs(item);
            return;
        }
        BigDecimal base = dois(item.getValorTotal()).subtract(dois(item.getValorPis())).subtract(dois(item.getValorCofins()))
                .subtract(dois(item.getValorIcms())).max(BigDecimal.ZERO);
        BigDecimal valorUf = valor(base, aliquotas.aliquotaIbsUf(), 2);
        BigDecimal valorMun = valor(base, aliquotas.aliquotaIbsMunicipio(), 2);
        item.setValorBaseIbsCbs(base);
        item.setAliquotaIbsUf(quatro(aliquotas.aliquotaIbsUf()));
        item.setValorIbsUf(valorUf);
        item.setAliquotaIbsMunicipio(quatro(aliquotas.aliquotaIbsMunicipio()));
        item.setValorIbsMunicipio(valorMun);
        item.setValorIbs(valorUf.add(valorMun));
        item.setAliquotaCbs(quatro(aliquotas.aliquotaCbs()));
        item.setValorCbs(valor(base, aliquotas.aliquotaCbs(), 2));
    }

    /** Classificação que o ERP sabe emitir: sem redução de alíquota (não modelada na NFC-e) nem restrição declarada. */
    public static boolean classificacaoEmitivel(ClassificacaoIbsCbsDTO classificacao) {
        return classificacao.motivoNaoSuportada() == null && !classificacao.reducaoAliquota();
    }

    private static void limparValoresIbsCbs(NotaFiscalConsumidorItem item) {
        item.setValorBaseIbsCbs(null);
        item.setAliquotaIbsUf(null);
        item.setValorIbsUf(null);
        item.setAliquotaIbsMunicipio(null);
        item.setValorIbsMunicipio(null);
        item.setValorIbs(null);
        item.setAliquotaCbs(null);
        item.setValorCbs(null);
    }

    private static String semPrefixo(String valor, String prefixo) {
        if (valor == null) {
            return null;
        }
        return valor.startsWith(prefixo) ? valor.substring(prefixo.length()) : valor;
    }

    private static BigDecimal valor(BigDecimal base, BigDecimal aliquota, int casas) {
        return base.multiply(aliquota).divide(CEM, casas, RoundingMode.HALF_UP);
    }

    private static BigDecimal dois(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal quatro(BigDecimal v) {
        return v.setScale(4, RoundingMode.HALF_UP);
    }
}
