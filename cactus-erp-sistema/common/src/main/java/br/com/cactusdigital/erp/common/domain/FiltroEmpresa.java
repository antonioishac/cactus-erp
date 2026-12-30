package br.com.cactusdigital.erp.common.domain;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import java.util.function.Supplier;

/**
 * Filtro Hibernate sempre ligado (listas e busca por id): usuário só enxerga linhas da empresa do token. Para
 * aplicar numa entidade: {@code @Filter(name = FiltroEmpresa.NOME)}. Não alcança SQL nativo.
 */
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
