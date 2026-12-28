package br.com.cactusdigital.erp.ged.service;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;

final class EmpresaDoUsuario {

    private EmpresaDoUsuario() {
    }

    /** Empresa ativa do token; {@code null} para token de serviço ou usuário sem empresa. */
    static Long id() {
        Long empresaId = EscopoEmpresa.restrita();
        return empresaId == null || empresaId < 0 ? null : empresaId;
    }
}
