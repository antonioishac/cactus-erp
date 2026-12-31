package br.com.cactusdigital.erp.fiscal.sefaz;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Alíquotas efetivas de IBS/CBS do Simples Nacional no CT-e ({@code gTribSN}, NT 2026.005; {@code
 * cactus.fiscal.cte.simples-nacional.*}). Dependem do anexo/faixa da empresa (contador): sem valor configurado, a
 * homologação envia zero e a produção recusa.
 *
 * @param percentualIbs {@code pIBSSN} (%).
 * @param percentualCbs {@code pCBSSN} (%).
 */
@ConfigurationProperties("cactus.fiscal.cte.simples-nacional")
public record CteSimplesNacionalProperties(BigDecimal percentualIbs, BigDecimal percentualCbs) {
}
