package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import java.math.BigDecimal;

/**
 * Parâmetros que a NT não fixa por cClassTrib e que o operador informa por configuração: o percentual de diferimento
 * ({@code pDif}, UB22/UB41/UB60) e a classificação "regular" do grupo {@code gTribRegular} (UB69/UB70). Ver
 * {@code RegrasEmissaoIbsCbs}.
 */
public record ExtensoesIbsCbs(BigDecimal percentualDiferimento, ClassificacaoIbsCbsDTO classificacaoRegular) {

    public static final ExtensoesIbsCbs NENHUMA = new ExtensoesIbsCbs(null, null);
}
