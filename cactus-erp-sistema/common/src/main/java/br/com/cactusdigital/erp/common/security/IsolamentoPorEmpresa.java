package br.com.cactusdigital.erp.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Import;

/**
 * Liga no serviço a validação do {@code empresaId} recebido (URL e corpo). Os registros em si são filtrados nas
 * entidades anotadas com {@code @Filter(name = FiltroEmpresa.NOME)}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(IsolamentoEmpresaConfig.class)
public @interface IsolamentoPorEmpresa {
}
