package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.entity.SituacaoInventario;
import br.com.cactusdigital.erp.estoque.entity.TipoInventario;
import org.springframework.security.core.context.SecurityContextHolder;

/** Contagem cega em andamento: só quem gerencia o inventário recebe saldo do sistema e diferença. */
public final class ContagemCega {

    private ContagemCega() {
    }

    public static boolean oculta(TipoInventario tipo, SituacaoInventario situacao) {
        if (tipo != TipoInventario.CEGA
                || (situacao != SituacaoInventario.ABERTO && situacao != SituacaoInventario.EM_CONTAGEM)) {
            return false;
        }
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null || auth.getAuthorities().stream()
                .noneMatch(a -> "ESTOQUE_INVENTARIO_GERENCIAR".equals(a.getAuthority()));
    }
}
