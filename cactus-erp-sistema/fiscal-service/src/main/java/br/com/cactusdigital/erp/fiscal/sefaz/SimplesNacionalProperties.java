package br.com.cactusdigital.erp.fiscal.sefaz;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code cAtivSN} e {@code gTribSN} da NF-e do Simples Nacional (NT 2026.005 v1.01; obrigatórios a partir de 01/03/2027,
 * Ato Conjunto RFB/CGIBS 7/2026). Desligado por padrão: código de atividade e alíquotas efetivas dependem do contador,
 * não há valor padrão para nenhum deles.
 *
 * @param habilitado liga a emissão dos campos.
 * @param inicio primeira data de emissão que leva os campos (padrão 01/03/2027; antecipe só para homologação).
 * @param regimeRegular a empresa optou pelo regime regular do IBS/CBS ({@code tpRegimeIBSCBS=1}).
 * @param codigoAtividade {@code cAtivSN} (01, 02, 03, 04 ou 90) dos itens sem exceção por NCM.
 * @param codigoAtividadePorNcm exceções: NCM (ou prefixo de NCM) para {@code cAtivSN}; vale o prefixo mais longo.
 * @param aliquotas alíquotas efetivas por vigência; vale a de {@code inicio} mais recente até a data de emissão.
 */
@ConfigurationProperties("cactus.fiscal.ibs-cbs.simples-nacional")
public record SimplesNacionalProperties(boolean habilitado, LocalDate inicio, boolean regimeRegular, String codigoAtividade,
        Map<String, String> codigoAtividadePorNcm, List<Vigencia> aliquotas) {

    public static final LocalDate INICIO_OBRIGATORIEDADE = LocalDate.of(2027, 3, 1);

    /**
     * @param percentualIbs {@code pIBSSN} (%).
     * @param percentualCbs {@code pCBSSN} (%).
     */
    public record Vigencia(LocalDate inicio, BigDecimal percentualIbs, BigDecimal percentualCbs) {
    }

    public SimplesNacionalProperties {
        inicio = inicio == null ? INICIO_OBRIGATORIEDADE : inicio;
        codigoAtividadePorNcm = codigoAtividadePorNcm == null ? Map.of() : codigoAtividadePorNcm;
        aliquotas = aliquotas == null ? List.of() : aliquotas;
    }

    public static SimplesNacionalProperties desligado() {
        return new SimplesNacionalProperties(false, null, false, null, null, null);
    }
}
