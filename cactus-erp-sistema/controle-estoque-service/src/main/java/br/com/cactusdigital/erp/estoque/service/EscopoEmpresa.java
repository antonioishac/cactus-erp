package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.entity.Deposito;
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

    public static boolean permite(Long empresaId) {
        Long restrita = restrita();
        return restrita == null || restrita.equals(empresaId);
    }

    public static void exigir(Long empresaId) {
        if (!permite(empresaId)) {
            throw new AccessDeniedException("Registro de outra empresa");
        }
    }

    public static void exigir(Deposito deposito) {
        if (restrita() != null) {
            exigir(deposito.getEmpresaId());
        }
    }
}
