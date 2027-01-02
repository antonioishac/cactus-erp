package br.com.cactuserp.pdv.service.fiscal;

import br.com.cactuserp.pdv.entity.Produto;
import com.fincatto.documentofiscal.nfe400.classes.NFNotaInfoImpostoTributacaoIBSCBS;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNotaInfoIBSCBSTot;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNotaInfoItemImpostoIBSCBS;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNotaInfoItemImpostoIBSCBSTIBS;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reforma Tributária na NFC-e: grupo UB (IBS/CBS) do item e grupo W03 dos totais, pela NT 2025.002-RTC (v1.61), que
 * vale para NF-e e NFC-e. Espelha o {@code CalculadoraIbsCbs}/{@code NfeDocumentoBuilder} do fiscal-service do ERP
 * (mesma biblioteca, mesmas fórmulas) — o PDV opera offline e não consulta o ERP na hora da venda, por isso a regra
 * vive aqui, alimentada pelo CST/cClassTrib sincronizados no produto.
 *
 * <h3>Quando o grupo é gerado</h3>
 * <ul>
 *   <li>Só emitente Regime Normal (CRT 3). Simples/MEI (CRT 1, 2, 4): a NT diz que as orientações saem em NT futura —
 *       nunca gerado.</li>
 *   <li>Só quando o produto tem CST + cClassTrib. <b>Sem dado = sem grupo e um aviso no log, nunca bloqueio</b>: em
 *       produção a SEFAZ não rejeita a falta do grupo (a obrigação é legal, não de validação) e a venda no balcão não
 *       pode parar por cadastro incompleto.</li>
 *   <li>CST 000/010/011: grupo {@code gIBSCBS} integral. CST 200: idem com {@code gRed} ({@code pRedAliq} sincronizado do
 *       ERP; {@code pAliqEfet = alíquota × (1 − pRedAliq/100)}); sem percentual = sem grupo e aviso. CST 400/410
 *       (isenção/imunidade): só CST + cClassTrib. Os demais (diferimento, suspensão, monofásica, tributação regular...)
 *       exigem dados que o PDV não recebe: sem grupo e aviso, como acima.</li>
 *   <li>Alíquotas por ano da emissão: 2025/2026 fixadas pela NT (IBS-UF 0,1%, IBS-município 0%, CBS 0,9%, mesmos
 *       valores de {@code aliquota_ibs_cbs_vigencia} do ERP). Ano sem alíquota oficial (2028+) com produto classificado
 *       é recusado ({@link NfceConfiguracaoException}), como o 422 da NF-e: nunca alíquota inventada.</li>
 * </ul>
 *
 * <p>Base: {@code vProd − vDesc + vOutro − vPIS − vCOFINS − vICMS}, cada termo a 2 casas (a SEFAZ confere com os
 * valores do XML, tolerância 0,01). Componente puro (sem rede, sem banco).
 */
public class IbsCbsNfce {

    private static final Logger LOGGER = LoggerFactory.getLogger(IbsCbsNfce.class);
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final Set<String> CST_COM_VALORES = Set.of("000", "010", "011", "200");
    private static final String CST_REDUCAO = "200";
    private static final Set<String> CST_SEM_VALORES = Set.of("400", "410");
    private static final Aliquotas ALIQUOTAS_2025_2026 = new Aliquotas(new BigDecimal("0.1000"), BigDecimal.ZERO.setScale(4), new BigDecimal("0.9000"));
    /** LC 214 arts. 344 e 347; Resolução do Senado 61/2026 e Ato Conjunto RFB/CGIBS 29/2026 (CBS 10,5% − 0,1). */
    private static final Aliquotas ALIQUOTAS_2027 = new Aliquotas(new BigDecimal("0.0500"), new BigDecimal("0.0500"), new BigDecimal("10.4000"));
    private static final Map<Integer, Aliquotas> ALIQUOTAS_POR_ANO = Map.of(2025, ALIQUOTAS_2025_2026, 2026, ALIQUOTAS_2025_2026, 2027, ALIQUOTAS_2027);

    private final boolean habilitado;

    public IbsCbsNfce(boolean habilitado) {
        this.habilitado = habilitado;
    }

    public record Aliquotas(BigDecimal ibsUf, BigDecimal ibsMunicipio, BigDecimal cbs) {
    }

    /** Grupo do item e os valores que alimentam o total W03 ({@code base} nula = item sem valores). */
    public record ItemIbsCbs(NFNotaInfoItemImpostoIBSCBS grupo, BigDecimal base, BigDecimal ibsUf, BigDecimal ibsMunicipio, BigDecimal cbs) {
    }

    public static Optional<Aliquotas> aliquotas(int ano) {
        return Optional.ofNullable(ALIQUOTAS_POR_ANO.get(ano));
    }

    /**
     * @param regimeNormal emitente CRT 3.
     * @return o grupo do item, ou vazio quando não se aplica / falta dado (com aviso).
     */
    public Optional<ItemIbsCbs> item(boolean regimeNormal, Produto produto, int numeroItem, LocalDateTime emissao, BigDecimal bruto,
                                     BigDecimal desconto, BigDecimal outros, BigDecimal icms, BigDecimal pis, BigDecimal cofins) {
        if (!habilitado || !regimeNormal) {
            return Optional.empty();
        }
        String cst = produto.getCstIbsCbs() == null ? "" : produto.getCstIbsCbs().trim();
        String classificacao = produto.getClassificacaoIbsCbs() == null ? "" : produto.getClassificacaoIbsCbs().trim();
        if (cst.isEmpty() || classificacao.isEmpty()) {
            LOGGER.warn("NFC-e: item {} (produto #{}) sem CST/cClassTrib de IBS/CBS sincronizado do ERP; grupo UB não gerado "
                    + "(obrigação legal desde 2026, a SEFAZ não rejeita a falta). Classifique o produto no ERP.", numeroItem, produto.getId());
            return Optional.empty();
        }
        if (!CST_COM_VALORES.contains(cst) && !CST_SEM_VALORES.contains(cst)) {
            LOGGER.warn("NFC-e: item {} (produto #{}) com CST IBS/CBS {} que o PDV ainda não emite (exige grupos próprios); "
                    + "grupo UB não gerado.", numeroItem, produto.getId(), cst);
            return Optional.empty();
        }
        boolean reducao = CST_REDUCAO.equals(cst);
        BigDecimal reducaoIbs = reducao ? percentualReducao(produto.getPercReducaoIbs()) : null;
        BigDecimal reducaoCbs = reducao ? percentualReducao(produto.getPercReducaoCbs()) : null;
        if (reducao && reducaoIbs == null && reducaoCbs == null) {
            LOGGER.warn("NFC-e: item {} (produto #{}) com CST IBS/CBS 200 sem percentual de redução sincronizado; grupo UB não "
                    + "gerado. Recalcule a tributação do produto no ERP e sincronize.", numeroItem, produto.getId());
            return Optional.empty();
        }
        NFNotaInfoItemImpostoIBSCBS grupo = new NFNotaInfoItemImpostoIBSCBS();
        grupo.setCst(NFNotaInfoImpostoTributacaoIBSCBS.valueOfCodigo(cst));
        grupo.setcClassTrib(classificacao);
        if (CST_SEM_VALORES.contains(cst)) {
            return Optional.of(new ItemIbsCbs(grupo, null, null, null, null));
        }
        Aliquotas aliquotas = aliquotas(emissao.getYear()).orElseThrow(() -> new NfceConfiguracaoException(
                "Item " + numeroItem + " (produto #" + produto.getId() + ") com IBS/CBS, mas não há alíquota oficial cadastrada para "
                        + emissao.getYear() + " (nunca se inventa alíquota). Atualize o PDV quando a lei definir os valores."));

        BigDecimal base = dois(bruto).subtract(dois(desconto)).add(dois(outros)).subtract(dois(pis)).subtract(dois(cofins))
                .subtract(dois(icms)).max(BigDecimal.ZERO);
        BigDecimal efetivaUf = efetiva(aliquotas.ibsUf(), reducaoIbs);
        BigDecimal efetivaMun = efetiva(aliquotas.ibsMunicipio(), reducaoIbs);
        BigDecimal efetivaCbs = efetiva(aliquotas.cbs(), reducaoCbs);
        BigDecimal valorUf = valor(base, efetivaUf);
        BigDecimal valorMun = valor(base, efetivaMun);
        BigDecimal valorCbs = valor(base, efetivaCbs);

        NFNotaInfoItemImpostoIBSCBSTIBS g = new NFNotaInfoItemImpostoIBSCBSTIBS();
        g.setVBC(base);
        NFNotaInfoItemImpostoIBSCBSTIBS.GIBSUF uf = new NFNotaInfoItemImpostoIBSCBSTIBS.GIBSUF();
        uf.setPIBSUF(aliquotas.ibsUf());
        gRed(reducaoIbs, efetivaUf).ifPresent(uf::setGRed);
        uf.setVIBSUF(valorUf);
        g.setGIBSUF(uf);
        NFNotaInfoItemImpostoIBSCBSTIBS.GIBSMun mun = new NFNotaInfoItemImpostoIBSCBSTIBS.GIBSMun();
        mun.setPIBSMun(aliquotas.ibsMunicipio());
        gRed(reducaoIbs, efetivaMun).ifPresent(mun::setGRed);
        mun.setVIBSMun(valorMun);
        g.setGIBSMun(mun);
        g.setVIBS(valorUf.add(valorMun));
        NFNotaInfoItemImpostoIBSCBSTIBS.GCBS gcbs = new NFNotaInfoItemImpostoIBSCBSTIBS.GCBS();
        gcbs.setPCBS(aliquotas.cbs());
        gRed(reducaoCbs, efetivaCbs).ifPresent(gcbs::setGRed);
        gcbs.setVCBS(valorCbs);
        g.setGCBS(gcbs);
        grupo.setGIBSCBS(g);
        return Optional.of(new ItemIbsCbs(grupo, base, valorUf, valorMun, valorCbs));
    }

    /** Grupo W03 = soma dos itens com valores; vazio se nenhum item tem (nota só com isenção/imunidade ou sem grupo). */
    public Optional<NFNotaInfoIBSCBSTot> total(List<ItemIbsCbs> itens) {
        List<ItemIbsCbs> comValores = itens.stream().filter(i -> i.base() != null).toList();
        if (comValores.isEmpty()) {
            return Optional.empty();
        }
        BigDecimal base = soma(comValores, ItemIbsCbs::base);
        BigDecimal uf = soma(comValores, ItemIbsCbs::ibsUf);
        BigDecimal mun = soma(comValores, ItemIbsCbs::ibsMunicipio);
        BigDecimal cbsTotal = soma(comValores, ItemIbsCbs::cbs);

        NFNotaInfoIBSCBSTot.GIBS.GIBSUF totUf = new NFNotaInfoIBSCBSTot.GIBS.GIBSUF();
        totUf.setVDif(BigDecimal.ZERO.setScale(2));
        totUf.setVDevTrib(BigDecimal.ZERO.setScale(2));
        totUf.setVIBSUF(uf);
        NFNotaInfoIBSCBSTot.GIBS.GIBSMun totMun = new NFNotaInfoIBSCBSTot.GIBS.GIBSMun();
        totMun.setVDif(BigDecimal.ZERO.setScale(2));
        totMun.setVDevTrib(BigDecimal.ZERO.setScale(2));
        totMun.setVIBSMun(mun);
        NFNotaInfoIBSCBSTot.GIBS ibs = new NFNotaInfoIBSCBSTot.GIBS();
        ibs.setGIBSUF(totUf);
        ibs.setGIBSMun(totMun);
        ibs.setVIBS(uf.add(mun));
        ibs.setVCredPres(BigDecimal.ZERO.setScale(2));
        ibs.setVCredPresCondSus(BigDecimal.ZERO.setScale(2));
        NFNotaInfoIBSCBSTot.GCBS cbs = new NFNotaInfoIBSCBSTot.GCBS();
        cbs.setVDif(BigDecimal.ZERO.setScale(2));
        cbs.setVDevTrib(BigDecimal.ZERO.setScale(2));
        cbs.setVCBS(cbsTotal);
        cbs.setVCredPres(BigDecimal.ZERO.setScale(2));
        cbs.setVCredPresCondSus(BigDecimal.ZERO.setScale(2));
        NFNotaInfoIBSCBSTot total = new NFNotaInfoIBSCBSTot();
        total.setVBCIBSCBS(base);
        total.setGIBS(ibs);
        total.setGCBS(cbs);
        return Optional.of(total);
    }

    /** Redução válida (0 < p ≤ 100) a 4 casas; zero ou ausente = sem {@code gRed} naquele tributo, como na NF-e. */
    private static BigDecimal percentualReducao(BigDecimal v) {
        return v == null || v.signum() <= 0 || v.compareTo(CEM) > 0 ? null : v.setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal efetiva(BigDecimal aliquota, BigDecimal reducao) {
        if (reducao == null) {
            return aliquota;
        }
        return aliquota.multiply(BigDecimal.ONE.subtract(reducao.divide(CEM, 10, RoundingMode.HALF_UP))).setScale(4, RoundingMode.HALF_UP);
    }

    private static Optional<NFNotaInfoItemImpostoIBSCBSTIBS.GRed> gRed(BigDecimal reducao, BigDecimal aliquotaEfetiva) {
        if (reducao == null) {
            return Optional.empty();
        }
        NFNotaInfoItemImpostoIBSCBSTIBS.GRed grupo = new NFNotaInfoItemImpostoIBSCBSTIBS.GRed();
        grupo.setPRedAliq(reducao);
        grupo.setPAliqEfet(aliquotaEfetiva);
        return Optional.of(grupo);
    }

    private static BigDecimal soma(List<ItemIbsCbs> itens, java.util.function.Function<ItemIbsCbs, BigDecimal> campo) {
        return itens.stream().map(campo).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal valor(BigDecimal base, BigDecimal aliquota) {
        return base.multiply(aliquota).divide(CEM, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal dois(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP);
    }
}
