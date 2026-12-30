/**
 * O {@code @FilterDef} fica no pacote porque o Hibernate processa anotações de pacote antes das entidades. Num
 * {@code @MappedSuperclass} sem filhas ele dependia da ordem do scan, e o fiscal não subia ("undefined filter").
 */
@FilterDef(name = FiltroEmpresa.NOME, autoEnabled = true, applyToLoadByKey = true,
        defaultCondition = "(:empresaId = 0 or empresa_id is null or empresa_id = :empresaId)",
        parameters = @ParamDef(name = "empresaId", type = Long.class, resolver = FiltroEmpresa.Resolver.class))
package br.com.cactusdigital.erp.common.domain;

import org.hibernate.annotations.FilterDef;
import org.hibernate.annotations.ParamDef;
