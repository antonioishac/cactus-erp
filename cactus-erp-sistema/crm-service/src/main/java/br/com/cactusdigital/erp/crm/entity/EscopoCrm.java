package br.com.cactusdigital.erp.crm.entity;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import java.util.function.Supplier;
import org.springframework.security.core.context.SecurityContextHolder;

/** Registro sem empresa (anterior à separação) só aparece para quem gerencia o CRM. */
public final class EscopoCrm {

    public static final String NOME = "escopoCrm";

    static final String CONDICAO =
            "(:empresaId = 0 or empresa_id = :empresaId or (empresa_id is null and :semEmpresa = 1))";

    /** Empresa de um registro novo sem pai; {@code null} para token de serviço ou usuário sem empresa. */
    public static Long empresaDoUsuario() {
        Long empresaId = EscopoEmpresa.restrita();
        return empresaId == null || empresaId < 0 ? null : empresaId;
    }

    public static class Empresa implements Supplier<Long> {
        @Override
        public Long get() {
            Long empresaId = EscopoEmpresa.restrita();
            return empresaId == null ? 0L : empresaId;
        }
    }

    public static class VeSemEmpresa implements Supplier<Integer> {
        @Override
        public Integer get() {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            return auth != null && auth.getAuthorities().stream().anyMatch(a -> "CRM_GERENCIAR".equals(a.getAuthority())) ? 1 : 0;
        }
    }
}
