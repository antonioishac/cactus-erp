package br.com.cactusdigital.erp.common.domain;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import jakarta.persistence.MappedSuperclass;
import java.util.function.Supplier;
import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;

/**
 * Filtro Hibernate sempre ligado (listas e busca por id): usuário só enxerga linhas da empresa do token. Para
 * aplicar numa entidade: {@code @Filter(name = FiltroEmpresa.NOME)}. Não alcança SQL nativo.
 */
@MappedSuperclass
@FilterDef(name = FiltroEmpresa.NOME, autoEnabled = true, applyToLoadByKey = true,
        defaultCondition = "(:empresaId = 0 or empresa_id is null or empresa_id = :empresaId)",
        parameters = @ParamDef(name = "empresaId", type = Long.class, resolver = FiltroEmpresa.Resolver.class))
public abstract class FiltroEmpresa {

    public static final String NOME = "escopoEmpresa";

    public static class Resolver implements Supplier<Long> {
        @Override
        public Long get() {
            Long empresaId = EscopoEmpresa.restrita();
            return empresaId == null ? 0L : empresaId;
        }
    }
}
