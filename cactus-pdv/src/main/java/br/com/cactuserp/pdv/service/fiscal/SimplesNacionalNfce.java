package br.com.cactuserp.pdv.service.fiscal;

import br.com.cactuserp.pdv.entity.Produto;
import com.fincatto.documentofiscal.nfe400.classes.NFNotaInfoImpostoTributacaoIBSCBS;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNotaInfoIBSCBSTot;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNotaInfoItemImpostoIBSCBS;
import com.fincatto.documentofiscal.nfe400.classes.nota.NFNotaInfoItemImpostoIBSCBSTribSN;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Simples Nacional na NFC-e (NT 2026.005 v1.01), CRT 1 sem regime regular: {@code cAtivSN} no produto, CST/cClassTrib e
 * {@code gTribSN} no item (sem {@code gIBSCBS}) e {@code gTribSN} no total. A base do {@code gTribSN} não é definida pela
 * NT: usa a receita bruta do item, como no ERP. CRT 2 (sublimite) não é emitido pelo PDV.
 * <p>Como em {@link IbsCbsNfce}, dado que falta nunca bloqueia a venda (a SEFAZ não rejeita a falta do grupo no item):
 * o campo fica de fora com aviso no log.
 */
public class SimplesNacionalNfce {

    private static final Logger LOGGER = LoggerFactory.getLogger(SimplesNacionalNfce.class);
    private static final Set<String> CODIGOS = Set.of("01", "02", "03", "04", "90");
    private static final Set<String> CST_COM_VALORES = Set.of("000", "010", "011", "200");
    private static final Set<String> CST_SEM_VALORES = Set.of("400", "410");
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final SimplesNacionalNfceProperties propriedades;

    public SimplesNacionalNfce(SimplesNacionalNfceProperties propriedades) {
        this.propriedades = propriedades;
    }

    /** Grupo UB do item (sem {@code gTribSN} quando o CST não tem valores) e o que soma no total. */
    public record ItemSn(NFNotaInfoItemImpostoIBSCBS grupo, BigDecimal ibs, BigDecimal cbs) {
    }

    public boolean ativo(String crt, LocalDate emissao) {
        if (!propriedades.habilitado() || emissao.isBefore(propriedades.inicio())) {
            return false;
        }
        if ("2".equals(crt)) {
            LOGGER.warn("NFC-e: CRT 2 (sublimite excedido) não é coberto pelo PDV; cAtivSN/gTribSN não gerados.");
        }
        return "1".equals(crt);
    }

    public Optional<String> codigoAtividade(String ncm, int numeroItem) {
        String codigo = propriedades.codigoAtividadePorNcm().entrySet().stream()
                .filter(e -> ncm != null && ncm.startsWith(e.getKey()))
                .max(Comparator.comparingInt(e -> e.getKey().length()))
                .map(Map.Entry::getValue)
                .orElse(propriedades.codigoAtividade());
        if (codigo == null || !CODIGOS.contains(codigo.trim())) {
            LOGGER.warn("NFC-e: item {} (NCM {}) sem cAtivSN configurado; campo não gerado (obrigatório desde 01/03/2027).",
                    numeroItem, ncm);
            return Optional.empty();
        }
        return Optional.of(codigo.trim());
    }

    public Optional<ItemSn> item(Produto produto, int numeroItem, LocalDate emissao, BigDecimal receitaBruta) {
        String cst = produto.getCstIbsCbs() == null ? "" : produto.getCstIbsCbs().trim();
        String classificacao = produto.getClassificacaoIbsCbs() == null ? "" : produto.getClassificacaoIbsCbs().trim();
        if (classificacao.isEmpty() || (!CST_COM_VALORES.contains(cst) && !CST_SEM_VALORES.contains(cst))) {
            LOGGER.warn("NFC-e: item {} (produto #{}) sem CST/cClassTrib de IBS/CBS que o PDV emita; grupo UB não gerado.",
                    numeroItem, produto.getId());
            return Optional.empty();
        }
        NFNotaInfoItemImpostoIBSCBS grupo = new NFNotaInfoItemImpostoIBSCBS();
        grupo.setCst(NFNotaInfoImpostoTributacaoIBSCBS.valueOfCodigo(cst));
        grupo.setcClassTrib(classificacao);
        if (CST_SEM_VALORES.contains(cst)) {
            return Optional.of(new ItemSn(grupo, null, null));
        }
        SimplesNacionalNfceProperties.Vigencia vigencia = propriedades.aliquotas().stream()
                .filter(v -> v.inicio() != null && !v.inicio().isAfter(emissao))
                .max(Comparator.comparing(SimplesNacionalNfceProperties.Vigencia::inicio))
                .orElse(null);
        if (vigencia == null || vigencia.percentualIbs() == null || vigencia.percentualCbs() == null
                || vigencia.percentualIbs().signum() < 0 || vigencia.percentualCbs().signum() < 0) {
            LOGGER.warn("NFC-e: sem alíquotas efetivas do Simples vigentes em {}; gTribSN do item {} não gerado. Informe "
                    + "cactus.pdv.fiscal.ibs-cbs.simples-nacional.aliquotas com os valores do contador.", emissao, numeroItem);
            return Optional.empty();
        }
        BigDecimal pIbs = vigencia.percentualIbs().setScale(4, RoundingMode.HALF_UP);
        BigDecimal pCbs = vigencia.percentualCbs().setScale(4, RoundingMode.HALF_UP);
        BigDecimal base = receitaBruta.setScale(2, RoundingMode.HALF_UP);
        BigDecimal vIbs = base.multiply(pIbs).divide(CEM, 2, RoundingMode.HALF_UP);
        BigDecimal vCbs = base.multiply(pCbs).divide(CEM, 2, RoundingMode.HALF_UP);

        NFNotaInfoItemImpostoIBSCBSTribSN tributos = new NFNotaInfoItemImpostoIBSCBSTribSN();
        NFNotaInfoItemImpostoIBSCBSTribSN.GIBSSN ibs = new NFNotaInfoItemImpostoIBSCBSTribSN.GIBSSN();
        ibs.setPIBSSN(pIbs);
        ibs.setVIBSSN(vIbs);
        tributos.setGIBSSN(ibs);
        NFNotaInfoItemImpostoIBSCBSTribSN.GCBSSN cbs = new NFNotaInfoItemImpostoIBSCBSTribSN.GCBSSN();
        cbs.setPCBSSN(pCbs);
        cbs.setVCBSSN(vCbs);
        tributos.setGCBSSN(cbs);
        grupo.setGrupoTributacaoSimplesNacional(tributos);
        return Optional.of(new ItemSn(grupo, vIbs, vCbs));
    }

    /** Total W59h: só o {@code gTribSN}; vazio se nenhum item levou valores (rejeição 1276). */
    public Optional<NFNotaInfoIBSCBSTot> total(List<ItemSn> itens) {
        if (itens.stream().noneMatch(i -> i.cbs() != null)) {
            return Optional.empty();
        }
        NFNotaInfoIBSCBSTot.GTribSN sn = new NFNotaInfoIBSCBSTot.GTribSN();
        sn.setVIBSSN(soma(itens.stream().map(ItemSn::ibs).toList()));
        sn.setVCBSSN(soma(itens.stream().map(ItemSn::cbs).toList()));
        NFNotaInfoIBSCBSTot total = new NFNotaInfoIBSCBSTot();
        // Opcional no PL_010i v1.03, mas a biblioteca ainda exige: soma dos vBC dos itens = zero.
        total.setVBCIBSCBS(BigDecimal.ZERO.setScale(2));
        total.setGrupoTributacaoSimplesNacional(sn);
        return Optional.of(total);
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
    }
}
