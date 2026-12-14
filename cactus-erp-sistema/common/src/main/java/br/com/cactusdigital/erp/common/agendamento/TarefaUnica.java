package br.com.cactusdigital.erp.common.agendamento;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Tarefa agendada que roda em uma réplica por vez: se outra instância do serviço (no mesmo banco) já a está
 * executando, a chamada é pulada e o próximo agendamento tenta de novo.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface TarefaUnica {

    /** Nome curto e estável, único dentro do banco do serviço. */
    String value();
}
