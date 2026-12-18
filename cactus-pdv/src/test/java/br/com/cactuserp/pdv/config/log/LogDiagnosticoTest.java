package br.com.cactuserp.pdv.config.log;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;

class LogDiagnosticoTest {

    @Test
    void mascaraSegredosEDadosPessoais() {
        String t = MascaraDados.aplicar("senha=abc123 cpf 123.456.789-09 cnpj 12.345.678/0001-95 Authorization: Bearer abc.def.ghi "
                + "cartao 4111 1111 1111 1111 ok");
        assertThat(t).doesNotContain("abc123", "123.456.789-09", "12.345.678/0001-95", "abc.def.ghi", "4111 1111 1111 1111");
        assertThat(t).contains("ok");
    }

    @Test
    void codigoDeProtocoloTemFormatoEstavel() {
        assertThat(IncidenteService.novoCodigo()).matches("PDV-\\d{8}-[0-9A-F]{6}");
    }

    @Test
    void diagnosticoZipaLogsMesmoSemBanco(@TempDir Path tmp) throws Exception {
        Path logs = Files.createDirectory(tmp.resolve("logs"));
        Files.writeString(logs.resolve("pdv.log"), "linha de log");
        DiagnosticoService s = new DiagnosticoService(new JdbcTemplate(), "teste", null);
        Path zip = s.gerar(logs, tmp.resolve("diag"));
        try (ZipFile z = new ZipFile(zip.toFile())) {
            assertThat(z.getEntry("info.txt")).isNotNull();
            assertThat(z.getEntry("incidentes.txt")).isNotNull();
            assertThat(z.getEntry("logs/pdv.log")).isNotNull();
        }
    }
}
