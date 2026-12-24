package br.com.cactusdigital.erp.common.report;

import br.com.cactusdigital.erp.common.report.ResultadoRelatorio.Linha;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio.TipoLinha;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** CSV para planilha em pt-BR: separador ";", decimal com vírgula, UTF-8 com BOM. */
final class CsvRelatorio {

    private CsvRelatorio() {
    }

    static byte[] gerar(ResultadoRelatorio resultado, List<String> cabecalho) {
        boolean comRotulo = resultado.linhas().stream().anyMatch(l -> l.tipo() != TipoLinha.DETALHE);
        StringBuilder csv = new StringBuilder("\uFEFF");
        cabecalho.forEach(c -> linha(csv, List.of(texto(c))));
        List<String> titulos = new ArrayList<>();
        if (comRotulo) {
            titulos.add("");
        }
        resultado.colunas().forEach(c -> titulos.add(texto(c.titulo())));
        linha(csv, titulos);
        for (Linha l : resultado.linhas()) {
            List<String> celulas = new ArrayList<>();
            if (comRotulo) {
                celulas.add(texto(l.rotulo()));
            }
            for (ColunaRelatorio c : resultado.colunas()) {
                Object v = l.valores().get(c.chave());
                celulas.add(v == null ? "" : switch (c.tipo()) {
                    case NUMERO, MOEDA -> MotorRelatorio.numero(v).toPlainString().replace('.', ',');
                    case DATA -> MotorRelatorio.formatar(c, v);
                    case TEXTO -> texto(v.toString());
                });
            }
            linha(csv, celulas);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** Texto que começa como fórmula é neutralizado (injeção em planilha). */
    private static String texto(String valor) {
        String t = !valor.isEmpty() && "=+-@\t\r".indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
        return t.contains(";") || t.contains("\"") || t.contains("\n") || t.contains("\r")
                ? "\"" + t.replace("\"", "\"\"") + "\"" : t;
    }

    private static void linha(StringBuilder csv, List<String> celulas) {
        csv.append(String.join(";", celulas)).append("\r\n");
    }
}
