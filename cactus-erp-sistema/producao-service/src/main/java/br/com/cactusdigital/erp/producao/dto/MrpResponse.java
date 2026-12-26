package br.com.cactusdigital.erp.producao.dto;

import br.com.cactusdigital.erp.producao.service.CalculoMrp;
import java.util.List;

/** Sugestões do MRP (nada é gravado) e o que ficou fora da conta. */
public record MrpResponse(List<CalculoMrp.Linha> sugestoes, List<String> avisos) {
}
