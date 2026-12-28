package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.estoque.entity.SituacaoInventario;
import br.com.cactusdigital.erp.estoque.entity.TipoInventario;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/** Contagem cega em andamento: só quem gerencia o inventário recebe saldo do sistema e diferença. */
public final class ContagemCega {

    private ContagemCega() {
    }

    /** Oculta o saldo de quem não gerencia: sempre para quem só conta, e na contagem cega aberta para os demais. */
    public static boolean oculta(TipoInventario tipo, SituacaoInventario situacao) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) {
            return true;
        }
        var permissoes = auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
        if (permissoes.contains("ESTOQUE_INVENTARIO_GERENCIAR")) {
            return false;
        }
        return !permissoes.contains("ESTOQUE_CONSULTAR") || (tipo == TipoInventario.CEGA
                && (situacao == SituacaoInventario.ABERTO || situacao == SituacaoInventario.EM_CONTAGEM));
    }
}
