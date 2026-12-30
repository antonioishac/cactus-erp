package br.com.cactusdigital.erp.common.agendamento;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Implementa {@link TarefaUnica} com {@code GET_LOCK} do MySQL, sem tabela nem serviço novo. A trava é da
 * conexão, por isso uma conexão fica reservada enquanto a tarefa roda; se a réplica cair, o MySQL a libera.
 * Ela é aberta por fora do pool: com ela tirada do pool, tarefas disparadas no mesmo instante ocupavam todas
 * as conexões só com as travas e cada uma esperava outra para trabalhar, parando o serviço até o timeout.
 * Envolve a transação da tarefa (precedência máxima), para soltar a trava só depois do commit.
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10) // depois do ExposeInvocationInterceptor do Spring, antes da transação
@RequiredArgsConstructor
public class TarefaUnicaAspect {

    private static final Logger log = LoggerFactory.getLogger(TarefaUnicaAspect.class);
    /** O nome vale para o servidor inteiro: o banco no prefixo separa os serviços. */
    private static final String NOME = "CONCAT(DATABASE(), ':', ?)";

    private final DataSource dataSource;

    @Around("@annotation(tarefa)")
    public Object executar(ProceedingJoinPoint chamada, TarefaUnica tarefa) throws Throwable {
        try (Connection conexao = conexaoDaTrava()) {
            if (!consultar(conexao, "SELECT GET_LOCK(" + NOME + ", 0)", tarefa.value())) {
                log.debug("Tarefa {} já em execução em outra réplica", tarefa.value());
                return semExecutar(((MethodSignature) chamada.getSignature()).getReturnType());
            }
            try {
                return chamada.proceed();
            } finally {
                consultar(conexao, "SELECT RELEASE_LOCK(" + NOME + ")", tarefa.value());
            }
        }
    }

    private Connection conexaoDaTrava() throws SQLException {
        if (dataSource instanceof HikariDataSource pool) {
            return DriverManager.getConnection(pool.getJdbcUrl(), pool.getUsername(), pool.getPassword());
        }
        if (dataSource.isWrapperFor(HikariDataSource.class)) {
            HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
            return DriverManager.getConnection(pool.getJdbcUrl(), pool.getUsername(), pool.getPassword());
        }
        return dataSource.getConnection();
    }

    private static boolean consultar(Connection conexao, String sql, String nome) throws SQLException {
        try (PreparedStatement comando = conexao.prepareStatement(sql)) {
            comando.setString(1, nome);
            try (ResultSet resultado = comando.executeQuery()) {
                return resultado.next() && resultado.getInt(1) == 1;
            }
        }
    }

    private static Object semExecutar(Class<?> retorno) {
        return retorno == int.class ? 0 : null;
    }
}
