package br.com.cactusdigital.erp.common.report;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.export.JRPdfExporter;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.export.SimpleXlsxReportConfiguration;
import org.springframework.stereotype.Component;

/**
 * Compila/preenche/exporta relatórios a partir de um {@code .jrxml} escrito à mão (sem
 * iReport/Jaspersoft Studio disponível neste ambiente — ver ANÁLISE: MÓDULO DE RELATÓRIOS
 * no CLAUDE.md raiz; o XML é padrão-aberto, então continua editável depois numa
 * ferramenta visual se o usuário instalar uma). Reutilizável por qualquer serviço: cada
 * um mantém seus próprios {@code .jrxml} em {@code src/main/resources/reports/} e chama
 * {@link #gerar} passando o {@code List<record>} já calculado pela própria regra de
 * negócio do módulo — o engine nunca busca dado sozinho, só formata o que já foi
 * calculado.
 * <p>
 * Os records de dados são convertidos pra {@code Map<String, Object>} via reflexão sobre
 * {@link RecordComponent} (uma chave por componente, mesmo nome) antes de virar
 * {@link JRMapCollectionDataSource} — <b>não</b> {@code JRBeanCollectionDataSource}
 * (que usa Apache Commons BeanUtils por baixo, não {@code java.beans.Introspector}; Commons
 * BeanUtils não reconhece accessors de record, só o padrão clássico {@code getXxx()}/
 * {@code isXxx()} — descoberto testando ao vivo, não documentado). Um campo do template
 * ({@code $F{produtoId}}) resolve contra a chave {@code "produtoId"} do mapa.
 * <p>
 * {@link JasperReport}s compilados são cacheados em memória por caminho de classpath —
 * compilar (via {@code JRJdtCompiler}, ver {@code jasperreports.properties}) a cada
 * requisição seria trabalho repetido sem necessidade, o template não muda em runtime.
 */
@Component
public class ReportEngine {

    private static final Locale PT_BR = Locale.of("pt", "BR");

    private final Map<String, JasperReport> cacheDeTemplatesCompilados = new ConcurrentHashMap<>();

    /** Cabeçalho com a identidade da empresa; ausente (testes unitários) = sem parâmetros de empresa. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private EmpresaIdentidadeProvider identidadeProvider;

    /**
     * @param caminhoClasspathJrxml ex: {@code "reports/curva-abc.jrxml"} — resolvido via
     *                              {@link ClassLoader#getResourceAsStream(String)} contra
     *                              o classloader do serviço chamador (nunca o do
     *                              {@code common}), pra cada serviço manter seus próprios
     *                              templates em {@code src/main/resources/reports/}.
     * @param dados                a coleção já pronta (filtrada/calculada) a formatar —
     *                              tipicamente o mesmo {@code List<record>} já devolvido
     *                              pelo endpoint JSON irmão deste relatório.
     * @param parametros            valores extras que o template referencia via
     *                              {@code $P{...}} (ex: título, período consultado,
     *                              filtros aplicados) — nunca dado tabular, isso vai em
     *                              {@code dados}.
     */
    public byte[] gerar(ClassLoader classLoaderDoServico, String caminhoClasspathJrxml, Collection<?> dados,
            Map<String, Object> parametros, ReportFormat formato) {
        try {
            JasperReport template = compilar(classLoaderDoServico, caminhoClasspathJrxml);
            // JasperFillManager injeta o próprio datasource DENTRO do mapa de parâmetros
            // recebido (via put) — um Map.of(...) imutável (o jeito natural de montar
            // parâmetros do lado de quem chama) estoura UnsupportedOperationException em
            // runtime; por isso sempre copiamos pra um HashMap mutável aqui, nunca no
            // lado do chamador.
            Map<String, Object> preenchimento = new HashMap<>();
            if (identidadeProvider != null) {
                preenchimento.putAll(identidadeProvider.parametros());
            }
            preenchimento.putAll(parametros);
            // Números e datas sempre em pt-BR, independente do idioma do servidor.
            preenchimento.put(JRParameter.REPORT_LOCALE, PT_BR);
            JasperPrint impresso = JasperFillManager.fillReport(template, preenchimento,
                    new JRMapCollectionDataSource(paraLinhasDeMapa(dados)));
            return exportar(impresso, formato);
        } catch (JRException | RuntimeException e) {
            throw new ReportGenerationException(
                    "Falha ao gerar relatório '" + caminhoClasspathJrxml + "' em formato " + formato, e);
        }
    }

    /**
     * Exporta o resultado do {@link MotorRelatorio} (colunas escolhidas pelo usuário, sem .jrxml), com
     * filtros aplicados, data, usuário e empresa no cabeçalho.
     *
     * @param filtrosDoServico o que o serviço já filtrou na busca (período, filial); pode ser vazio.
     */
    public byte[] gerarDinamico(String titulo, String filtrosDoServico, ResultadoRelatorio resultado, ReportFormat formato) {
        Map<String, Object> preenchimento = new HashMap<>();
        if (identidadeProvider != null) {
            preenchimento.putAll(identidadeProvider.parametros());
        }
        String filtros = java.util.stream.Stream.of(filtrosDoServico, resultado.filtrosAplicados())
                .filter(f -> f != null && !f.isBlank()).collect(java.util.stream.Collectors.joining("; "));
        preenchimento.put("P_TITULO", titulo);
        preenchimento.put("P_FILTROS", filtros.isEmpty() ? "Sem filtros" : "Filtros: " + filtros);
        preenchimento.put("P_DATA_GERACAO", LocalDateTime.now()
                .format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
        preenchimento.putIfAbsent("P_EMITIDO_POR", "sistema");
        preenchimento.put(JRParameter.REPORT_LOCALE, PT_BR);
        if (formato == ReportFormat.CSV) {
            return CsvRelatorio.gerar(resultado, List.of(titulo, (String) preenchimento.get("P_FILTROS"),
                    "Emitido em " + preenchimento.get("P_DATA_GERACAO") + " por " + preenchimento.get("P_EMITIDO_POR")
                            + " - " + preenchimento.getOrDefault("P_EMPRESA_NOME", "Cactus ERP")));
        }
        try {
            JasperReport template = JasperCompileManager
                    .compileReport(LayoutDinamico.desenhar(resultado, formato == ReportFormat.XLSX));
            return exportar(JasperFillManager.fillReport(template, preenchimento,
                    new JRMapCollectionDataSource(LayoutDinamico.linhas(resultado))), formato);
        } catch (JRException | RuntimeException e) {
            throw new ReportGenerationException("Falha ao exportar relatório '" + titulo + "' em " + formato, e);
        }
    }

    private List<Map<String, ?>> paraLinhasDeMapa(Collection<?> dados) {
        List<Map<String, ?>> linhas = new ArrayList<>(dados.size());
        for (Object registro : dados) {
            linhas.add(paraMapa(registro));
        }
        return linhas;
    }

    private Map<String, Object> paraMapa(Object registro) {
        if (registro instanceof Map<?, ?> linha) {
            // Linha já montada (ver ReportRows.comColunas): record + colunas extras, ex: nomes resolvidos.
            Map<String, Object> copia = new LinkedHashMap<>();
            linha.forEach((chave, valor) -> copia.put(String.valueOf(chave), paraValorDeTemplate(valor)));
            return copia;
        }
        if (!registro.getClass().isRecord()) {
            throw new ReportGenerationException(
                    "ReportEngine só aceita records como linha de dado — recebido " + registro.getClass(), null);
        }
        Map<String, Object> mapa = new LinkedHashMap<>();
        for (RecordComponent componente : registro.getClass().getRecordComponents()) {
            try {
                mapa.put(componente.getName(), paraValorDeTemplate(componente.getAccessor().invoke(registro)));
            } catch (ReflectiveOperationException e) {
                throw new ReportGenerationException(
                        "Falha ao ler campo '" + componente.getName() + "' do record " + registro.getClass(), e);
            }
        }
        return mapa;
    }

    /**
     * {@code java.time.LocalDate}/{@code LocalDateTime} não respeitam o atributo
     * {@code pattern} do {@code <textField>} de forma confiável na série 6.x (achado
     * testando ao vivo: campo exibido em ISO — "2026-09-03" — em vez do formato pedido no
     * template) — convertidos aqui pra {@code java.sql.Date}/{@code Timestamp}
     * ({@code java.util.Date} por baixo, cujo {@code pattern} sempre usou
     * {@code SimpleDateFormat}, caminho maduro/estável desde a origem do JasperReports).
     * Declarar o campo como {@code java.util.Date} no {@code .jrxml} (não mais
     * {@code java.time.LocalDate}) é o que torna essa conversão efetiva.
     * <p>
     * {@code Instant} (ex: {@code EstoqueMovimentoResponse.dataMovimento}, auditoria
     * {@code criadoEm}/{@code atualizadoEm} de toda {@code BaseEntity}) segue o mesmo
     * motivo/solução — convertido pra {@code java.util.Date} puro via
     * {@code Date.from(Instant)}; campo também declarado {@code java.util.Date} no
     * {@code .jrxml}.
     * <p>
     * {@code Enum} vira {@code name()} — alguns DTOs de resposta JSON já existentes
     * (ex: {@code BalanceteItemResponse.tipo}/{@code natureza}) expõem o enum cru de
     * propósito pra API; não faz sentido mudar a resposta JSON só pra servir o relatório,
     * então a conversão acontece aqui, de forma genérica, sem precisar de um record
     * paralelo "só pra PDF" por módulo. Declarar o campo como {@code java.lang.String} no
     * {@code .jrxml} é o que torna isso efetivo.
     */
    private Object paraValorDeTemplate(Object valor) {
        if (valor instanceof LocalDate data) {
            return java.sql.Date.valueOf(data);
        }
        if (valor instanceof LocalDateTime dataHora) {
            return Timestamp.valueOf(dataHora);
        }
        if (valor instanceof java.time.Instant instante) {
            return java.util.Date.from(instante);
        }
        if (valor instanceof Enum<?> enumValor) {
            return enumValor.name();
        }
        return valor;
    }

    private JasperReport compilar(ClassLoader classLoaderDoServico, String caminhoClasspathJrxml) {
        return cacheDeTemplatesCompilados.computeIfAbsent(caminhoClasspathJrxml, caminho -> {
            try (InputStream jrxml = classLoaderDoServico.getResourceAsStream(caminho)) {
                if (jrxml == null) {
                    throw new ReportGenerationException(
                            "Template de relatório não encontrado no classpath: " + caminho, null);
                }
                return JasperCompileManager.compileReport(jrxml);
            } catch (JRException e) {
                throw new ReportGenerationException("Falha ao compilar template de relatório: " + caminho, e);
            } catch (java.io.IOException e) {
                throw new ReportGenerationException("Falha ao ler template de relatório: " + caminho, e);
            }
        });
    }

    private byte[] exportar(JasperPrint impresso, ReportFormat formato) throws JRException {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        switch (formato) {
            case PDF -> {
                JRPdfExporter exporter = new JRPdfExporter();
                exporter.setExporterInput(new SimpleExporterInput(impresso));
                exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(saida));
                exporter.exportReport();
            }
            case XLSX -> {
                JRXlsxExporter exporter = new JRXlsxExporter();
                exporter.setExporterInput(new SimpleExporterInput(impresso));
                exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(saida));
                SimpleXlsxReportConfiguration configuracao = new SimpleXlsxReportConfiguration();
                configuracao.setOnePagePerSheet(false);
                configuracao.setDetectCellType(true);
                configuracao.setCollapseRowSpan(false);
                exporter.setConfiguration(configuracao);
                exporter.exportReport();
            }
            case CSV -> throw new ReportGenerationException("CSV só está disponível no relatório dinâmico", null);
        }
        return saida.toByteArray();
    }
}
