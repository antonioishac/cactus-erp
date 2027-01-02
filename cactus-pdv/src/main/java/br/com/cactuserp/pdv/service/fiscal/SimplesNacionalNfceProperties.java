package br.com.cactuserp.pdv.service.fiscal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * {@code cAtivSN} e {@code gTribSN} na NFC-e do Simples Nacional ({@code cactus.pdv.fiscal.ibs-cbs.simples-nacional.*}),
 * mesmos campos do fiscal-service do ERP. Desligado por padrão e sem valor padrão de código ou alíquota (contador).
 * Só CRT 1 sem regime regular do IBS/CBS.
 *
 * @param inicio primeira data de emissão que leva os campos (padrão 01/03/2027; antecipe só para homologação).
 * @param codigoAtividade {@code cAtivSN} (01, 02, 03, 04 ou 90) dos itens sem exceção por NCM.
 * @param codigoAtividadePorNcm NCM (ou prefixo) para {@code cAtivSN}; vale o prefixo mais longo.
 * @param aliquotas alíquotas efetivas por vigência; vale a de {@code inicio} mais recente até a data da venda.
 */
@ConfigurationProperties("cactus.pdv.fiscal.ibs-cbs.simples-nacional")
public record SimplesNacionalNfceProperties(boolean habilitado, LocalDate inicio, String codigoAtividade,
                                            Map<String, String> codigoAtividadePorNcm, List<Vigencia> aliquotas) {

    public record Vigencia(LocalDate inicio, BigDecimal percentualIbs, BigDecimal percentualCbs) {
    }

    public SimplesNacionalNfceProperties {
        inicio = inicio == null ? LocalDate.of(2027, 3, 1) : inicio;
        codigoAtividadePorNcm = codigoAtividadePorNcm == null ? Map.of() : codigoAtividadePorNcm;
        aliquotas = aliquotas == null ? List.of() : aliquotas;
    }

    public static SimplesNacionalNfceProperties desligado() {
        return new SimplesNacionalNfceProperties(false, null, null, null, null);
    }
}
