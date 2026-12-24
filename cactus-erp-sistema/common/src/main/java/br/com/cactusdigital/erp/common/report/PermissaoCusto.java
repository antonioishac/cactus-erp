package br.com.cactusdigital.erp.common.report;

import org.springframework.security.core.Authentication;

/** Permissão própria para ver custo, margem e lucro (REL-01). */
public final class PermissaoCusto {

    public static final String AUTORIDADE = "CUSTO_CONSULTAR";

    private PermissaoCusto() {
    }

    public static boolean podeVer(Authentication autenticacao) {
        return autenticacao != null
                && autenticacao.getAuthorities().stream().anyMatch(a -> AUTORIDADE.equals(a.getAuthority()));
    }
}
