package br.com.cactusdigital.erp.fiscal.sefaz;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * IBS/CBS além do grupo padrão ({@code cactus.fiscal.ibs-cbs.*}). Tudo desligado por padrão: o que a NT 2025.002 v1.61
 * deixa em aberto (qual {@code pDif} e qual classificação regular por cClassTrib) só vale quando o operador informar.
 *
 * @param cstEstendidosHabilitado liga a emissão dos CST com grupos próprios (510/515 com {@code gDif}; classificações
 *        com tributação regular, como 550, com {@code gTribRegular}). Desligado = esses CST são recusados com 422.
 * @param percentualDiferimento {@code pDif} (%) aplicado a todo item de CST 510/515. A NT só diz "preencher de acordo
 *        com a tabela de alíquotas" e a tabela oficial de cClassTrib não traz o valor; sem ele, 510/515 são recusados.
 * @param classificacaoRegular cClassTrib (6 dígitos) que vai em {@code gTribRegular/cClassTribReg}, ou seja, "como seria
 *        a tributação se a condição resolutória/suspensiva não fosse cumprida" (UB68). A NT só valida que ele exista
 *        (UB69-10/UB70-10) e a tabela oficial não indica qual usar por operação; sem ele, a tributação regular é recusada.
 */
@ConfigurationProperties("cactus.fiscal.ibs-cbs")
public record IbsCbsProperties(boolean cstEstendidosHabilitado, BigDecimal percentualDiferimento, String classificacaoRegular) {
}
