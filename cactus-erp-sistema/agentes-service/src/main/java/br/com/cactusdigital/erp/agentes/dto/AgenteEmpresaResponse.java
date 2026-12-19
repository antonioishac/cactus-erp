package br.com.cactusdigital.erp.agentes.dto;

import br.com.cactusdigital.erp.agentes.entity.AgenteEmpresa;
import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;

public record AgenteEmpresaResponse(
        boolean iaHabilitada, PerfilModelo perfilPadrao, Long limiteMensalTokens, long tokensNoMes,
        boolean modeloNuvemDisponivel) {

    public static AgenteEmpresaResponse de(AgenteEmpresa e, long tokensNoMes, boolean nuvemDisponivel) {
        return new AgenteEmpresaResponse(e.isIaHabilitada(), e.getPerfilPadrao(), e.getLimiteMensalTokens(), tokensNoMes, nuvemDisponivel);
    }
}
