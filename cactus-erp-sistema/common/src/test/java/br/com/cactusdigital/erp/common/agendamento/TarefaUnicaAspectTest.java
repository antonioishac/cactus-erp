package br.com.cactusdigital.erp.common.agendamento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;

class TarefaUnicaAspectTest {

    @Test
    void travaNaoConsomeConexaoDoPool() throws Throwable {
        Connection conexao = mock(Connection.class);
        PreparedStatement comando = mock(PreparedStatement.class);
        ResultSet resultado = mock(ResultSet.class);
        when(conexao.prepareStatement(anyString())).thenReturn(comando);
        when(comando.executeQuery()).thenReturn(resultado);
        when(resultado.next()).thenReturn(true);
        when(resultado.getInt(1)).thenReturn(1);
        Driver driver = mock(Driver.class);
        when(driver.connect(anyString(), any())).thenAnswer(i -> "jdbc:trava:teste".equals(i.getArgument(0)) ? conexao : null);
        HikariDataSource pool = mock(HikariDataSource.class);
        when(pool.getJdbcUrl()).thenReturn("jdbc:trava:teste");
        ProceedingJoinPoint chamada = mock(ProceedingJoinPoint.class);
        when(chamada.proceed()).thenReturn("ok");
        TarefaUnica tarefa = mock(TarefaUnica.class);
        when(tarefa.value()).thenReturn("t");

        DriverManager.registerDriver(driver);
        try {
            assertThat(new TarefaUnicaAspect(pool).executar(chamada, tarefa)).isEqualTo("ok");
        } finally {
            DriverManager.deregisterDriver(driver);
        }

        verify(pool, never()).getConnection();
        verify(conexao).close();
    }
}
