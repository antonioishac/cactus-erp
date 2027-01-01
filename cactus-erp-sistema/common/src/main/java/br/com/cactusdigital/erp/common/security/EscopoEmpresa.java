package br.com.cactusdigital.erp.common.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Restringe o usuário à empresa ativa do token. Token de serviço (sem {@code usuarioId}) e rotinas internas sem
 * autenticação (fila, agendamento) não têm restrição.
 */
public final class EscopoEmpresa {

    private EscopoEmpresa() {
    }

    /** {@code null} = sem restrição; usuário sem empresa ativa recebe um id que não casa com nada. */
    public static Long restrita() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth
                && auth.getToken().getClaim("usuarioId") != null) {
            Number empresaId = auth.getToken().getClaim("empresaId");
            return empresaId == null ? -1L : empresaId.longValue();
        }
        return null;
    }

    /** Usuário do token, para auditoria; sem token de usuário vale o informado por quem chamou. */
    public static Long usuarioOu(Long informado) {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken auth
                && auth.getToken().getClaim("usuarioId") instanceof Number usuarioId) {
            return usuarioId.longValue();
        }
        return informado;
    }

    public static void exigir(Long empresaId) {
        Long restrita = restrita();
        if (restrita != null && !restrita.equals(empresaId)) {
            throw new AccessDeniedException("Registro de outra empresa");
        }
    }
}
