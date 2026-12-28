package br.com.cactusdigital.erp.ged.entity;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import java.util.function.Supplier;
import org.springframework.security.core.context.SecurityContextHolder;

/** Documento sem empresa (anterior à separação) só aparece para quem gerencia o GED. */
public final class EscopoDocumento {

    public static final String NOME = "escopoDocumento";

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
            return auth != null && auth.getAuthorities().stream().anyMatch(a -> "GED_GERENCIAR".equals(a.getAuthority())) ? 1 : 0;
        }
    }
}
