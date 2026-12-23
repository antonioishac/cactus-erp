package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.AgenteCredencial;
import br.com.cactusdigital.erp.agentes.entity.ProvedorIa;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

/** A chave nunca sai da API: só os 4 últimos caracteres, mascarados. */
public record CredencialResponse(
        Long id, ProvedorIa provedor, String urlBase, String modelo, String chaveMascarada, boolean ativa,
        long tokensEntradaMes, long tokensSaidaMes, Instant ultimoTesteEm, Boolean ultimoTesteOk) {

    public static CredencialResponse de(AgenteCredencial c) {
        boolean mesAtual = YearMonth.now(ZoneOffset.UTC).toString().equals(c.getMesReferencia());
        return new CredencialResponse(c.getId(), c.getProvedor(), c.getUrlBase(), c.getModelo(), "****" + c.getChaveUltimos4(),
                c.isAtiva(), mesAtual ? c.getTokensEntradaMes() : 0, mesAtual ? c.getTokensSaidaMes() : 0,
                c.getUltimoTesteEm(), c.getUltimoTesteOk());
    }
}
