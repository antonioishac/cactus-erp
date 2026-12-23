package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.sefaz.IbsCbsProperties;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * O que a NF-e do ERP emite em IBS/CBS (NT 2025.002-RTC v1.61, schema PL_010i) e o que recusa com 422.
 *
 * <p><b>Emitido sempre</b> (grupo {@code gIBSCBS} padrão, com {@code gRed} quando o CST pede): CST 000, 010, 011 e 200
 * (inclui redução de alíquota, também com percentuais diferentes de IBS e CBS); e, sem valores (só CST + cClassTrib),
 * 400 e 410.
 *
 * <p><b>Emitido só com {@code cactus.fiscal.ibs-cbs.cst-estendidos-habilitado=true}</b>:
 * <ul>
 *   <li>510/515 (diferimento): {@code gDif} em IBS-UF, IBS-Mun e CBS (UB21/UB40/UB59; vDif = vBC × alíquota efetiva × pDif —
 *       UB23-10/UB42-10/UB61-10). Exige {@code percentual-diferimento} configurado, porque a NT/tabela não fixa o pDif.</li>
 *   <li>classificação com {@code ind_gTribRegular=1} (todas as de CST 550 e as 200022/200024): {@code gTribRegular}
 *       (UB68-UB72d) e alíquotas zero no grupo principal (UB26-20/UB56-10, exceção 1). Exige {@code classificacao-regular}
 *       configurada, porque a NT só valida que ela exista e a tabela não diz qual usar por operação.</li>
 * </ul>
 *
 * <p><b>Recusado</b> (sem fonte de dado ou regra "implementação futura" na NT): 620 (monofásica — quantidades e alíquotas
 * ad rem por combustível), 800 (transferência de crédito), 810/811 (ajustes de competência / ZFM), 820, 830, e as
 * classificações que a tabela oficial não aceita em NF-e ({@code aceitaNfe=false}: todas de 220/221/222, 010/011 etc.).
 * Crédito presumido ({@code gCredPresOper}) não é emitido: a tabela só o <i>permite</i>, não o exige.
 */
@Component
@RequiredArgsConstructor
public class RegrasEmissaoIbsCbs {

    /** CST com {@code ind_gDif=1} na tabela oficial (grupo gDif obrigatório; vedado nos demais — UB21-UB59). */
    static final Set<String> CST_DIFERIMENTO = Set.of("510", "515");
    /** CST que o grupo padrão cobre sem parâmetros extras. */
    static final Set<String> CST_PADRAO = Set.of("000", "010", "011", "200", "400", "410");
    /** CST aceitos como "regular" no gTribRegular (tributação com alíquota, sem grupo próprio). */
    private static final Set<String> CST_REGULAR_VALIDOS = Set.of("000", "010", "011", "200");

    private final IbsCbsProperties propriedades;

    /** Motivo pelo qual a classificação não pode ir numa NF-e, ou vazio se pode (com as propriedades atuais). */
    public Optional<String> motivoRecusa(ClassificacaoIbsCbsDTO c) {
        if (c.codigo() == null || c.codigo().length() != 6 || c.cst() == null || !c.codigo().startsWith(c.cst())) {
            return Optional.of("CST " + c.cst() + " não corresponde aos 3 primeiros dígitos do cClassTrib " + c.codigo() + " (combinação inválida)");
        }
        if (c.motivoNaoSuportada() != null) {
            return Optional.of(c.motivoNaoSuportada());
        }
        if (!c.aceitaNfe()) {
            return Optional.of("a tabela oficial não aceita o cClassTrib " + c.codigo() + " em NF-e (modelo 55)");
        }
        String cst = c.cst();
        if (CST_DIFERIMENTO.contains(cst)) {
            return motivoDiferimento(cst);
        }
        if (c.tributacaoRegular()) {
            return motivoTributacaoRegular(c);
        }
        if (!CST_PADRAO.contains(cst)) {
            return Optional.of(motivoCstNaoEmitido(cst));
        }
        return Optional.empty();
    }

    /** A classificação do {@code gTribRegular} precisa ser uma tributação normal, emitível e sem diferimento/regular. */
    public Optional<String> motivoRecusaRegular(ClassificacaoIbsCbsDTO regular) {
        String prefixo = "classificação regular " + regular.codigo() + ": ";
        if (regular.tributacaoRegular() || !regular.exigeGrupoTributacao() || !CST_REGULAR_VALIDOS.contains(regular.cst())) {
            return Optional.of(prefixo + "precisa ser uma tributação com alíquota (CST 000, 010, 011 ou 200), sem diferimento e sem tributação regular");
        }
        return motivoRecusa(regular).map(m -> prefixo + m);
    }

    /** cClassTrib configurado para o {@code gTribRegular}, ou nulo. */
    public String codigoClassificacaoRegular() {
        String codigo = propriedades.classificacaoRegular();
        return codigo == null || codigo.isBlank() ? null : codigo.trim();
    }

    /** Parâmetros do cálculo para o que foi configurado ({@code classificacaoRegular} já buscada no cadastro, ou nula). */
    public ExtensoesIbsCbs extensoes(ClassificacaoIbsCbsDTO classificacaoRegular) {
        return new ExtensoesIbsCbs(propriedades.percentualDiferimento(), classificacaoRegular);
    }

    private Optional<String> motivoDiferimento(String cst) {
        if (!propriedades.cstEstendidosHabilitado()) {
            return Optional.of("CST " + cst + " (diferimento, grupo gDif) está desligado: ligue cactus.fiscal.ibs-cbs.cst-estendidos-habilitado");
        }
        BigDecimal pDif = propriedades.percentualDiferimento();
        if (pDif == null || pDif.signum() <= 0 || pDif.compareTo(BigDecimal.valueOf(100)) > 0) {
            return Optional.of("CST " + cst + " exige o percentual de diferimento (pDif, UB22/UB41/UB60), que a NT v1.61 e a tabela de cClassTrib "
                    + "não fixam: informe cactus.fiscal.ibs-cbs.percentual-diferimento (maior que 0 e até 100)");
        }
        return Optional.empty();
    }

    private Optional<String> motivoTributacaoRegular(ClassificacaoIbsCbsDTO c) {
        if (!propriedades.cstEstendidosHabilitado()) {
            return Optional.of("a classificação exige o grupo de tributação regular (gTribRegular, ind_gTribRegular=1), que está desligado: "
                    + "ligue cactus.fiscal.ibs-cbs.cst-estendidos-habilitado");
        }
        if (!"200".equals(c.cst()) && !"550".equals(c.cst())) {
            return Optional.of("CST " + c.cst() + " com tributação regular não é emitido pelo ERP");
        }
        if (codigoClassificacaoRegular() == null) {
            return Optional.of("a classificação exige gTribRegular (UB68-10), cuja classificação regular (cClassTribReg) a NT v1.61 não define por "
                    + "operação: informe cactus.fiscal.ibs-cbs.classificacao-regular");
        }
        return Optional.empty();
    }

    private static String motivoCstNaoEmitido(String cst) {
        return switch (cst) {
            case "620" -> "CST 620 (tributação monofásica, grupo gIBSCBSMono) não é emitido: exige quantidades e alíquotas ad rem por combustível "
                    + "que o ERP não tem";
            case "800" -> "CST 800 (transferência de crédito, grupo gTransfCred) não é emitido: exige os valores de IBS/CBS a transferir e a "
                    + "competência, que o ERP não tem";
            case "810" -> "CST 810 (ajuste de IBS na ZFM) não é emitido: exige o grupo gCredPresIBSZFM com valores que o ERP não tem";
            case "811" -> "CST 811 (ajustes) não é emitido: exige o grupo gAjusteCompet com valores que o ERP não tem";
            case "820" -> "CST 820 (tributação em documento específico) não é emitido em NF-e";
            case "830" -> "CST 830 (exclusão da base de cálculo) não é emitido: a regra de cálculo não está definida na NT v1.61";
            case "220", "221", "222" -> "CST " + cst + " (alíquota fixa / redução de base de cálculo) não é emitido em NF-e";
            default -> "CST " + cst + " exige grupos do XML ainda não emitidos pelo ERP";
        };
    }
}
