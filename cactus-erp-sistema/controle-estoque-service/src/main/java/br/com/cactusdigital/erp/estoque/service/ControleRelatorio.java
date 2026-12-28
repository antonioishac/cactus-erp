package br.com.cactusdigital.erp.estoque.service;

import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.data;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.moeda;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.numero;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.texto;

import br.com.cactusdigital.erp.common.report.ColunaRelatorio;
import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisico;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisicoItem;
import br.com.cactusdigital.erp.estoque.entity.Lote;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoqueLote;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.repository.CentralRelatorioRepository;
import br.com.cactusdigital.erp.estoque.service.CentralRelatorioService.Modelo;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Linhas dos relatórios de controle e auditoria (REL-05), sempre da empresa informada. */
@Component
@RequiredArgsConstructor
public class ControleRelatorio {

    private final CentralRelatorioRepository repository;

    static List<ColunaRelatorio> colunas(Modelo modelo) {
        ColunaRelatorio produto = texto("produto", "Produto");
        ColunaRelatorio deposito = texto("deposito", "Depósito");
        return switch (modelo) {
            case CONTROLE_INVENTARIOS -> List.of(data("data", "Abertura"), texto("inventario", "Inventário"),
                    texto("situacao", "Situação"), produto, deposito, texto("lote", "Lote"),
                    numero("sistema", "Sistema", false), numero("contada", "Contada", false),
                    numero("divergencia", "Divergência", true),
                    moeda("valor", "Divergência ao custo atual", true).comoSigilosa());
            case CONTROLE_ACURACIDADE -> List.of(data("data", "Abertura"), texto("inventario", "Inventário"),
                    texto("tipo", "Tipo"), deposito, numero("itens", "Itens", true),
                    numero("contados", "Contados", true), numero("divergentes", "Divergentes", true),
                    numero("acuracidade", "Acuracidade (%)", false));
            case CONTROLE_LOTE_VALIDADE -> List.of(produto, deposito, texto("lote", "Lote"),
                    data("validade", "Validade"), numero("dias", "Dias para vencer", false),
                    texto("situacao", "Situação"), numero("quantidade", "Quantidade", true));
            case CONTROLE_RASTREABILIDADE -> List.of(texto("lote", "Lote"), produto, data("data", "Data"),
                    data("validade", "Validade"), texto("tipo", "Tipo"), deposito,
                    numero("quantidade", "Quantidade", true), texto("origem", "Origem"),
                    texto("documento", "Documento"), texto("usuario", "Usuário"));
            case CONTROLE_NEGATIVOS -> List.of(produto, deposito, numero("quantidade", "Quantidade", true),
                    data("ultimaMovimentacao", "Última movimentação"));
            case GESTAO_AUDITORIA -> List.of(texto("usuario", "Usuário"), texto("tipo", "Tipo"),
                    numero("lancamentos", "Lançamentos", true), numero("quantidade", "Quantidade", true),
                    moeda("valor", "Valor", true).comoSigilosa(), data("ultimo", "Último lançamento"));
            default -> throw new IllegalArgumentException(modelo.name());
        };
    }

    /** {@code inicio}/{@code fim} só vêm nos relatórios por período (fim exclusivo). */
    List<Map<String, Object>> linhas(Modelo modelo, Long empresaId, Long depositoId, Long produtoId, Instant inicio,
            Instant fim) {
        return switch (modelo) {
            case CONTROLE_INVENTARIOS -> inventarios(empresaId,
                    itensVisiveis(empresaId, inicio, fim, depositoId, produtoId));
            case CONTROLE_ACURACIDADE -> acuracidade(
                    itensVisiveis(empresaId, inicio, fim, depositoId, produtoId));
            case CONTROLE_LOTE_VALIDADE -> repository.saldosLote(empresaId, depositoId, produtoId).stream()
                    .map(s -> validade(s, LocalDate.now(ZoneOffset.UTC))).toList();
            case CONTROLE_RASTREABILIDADE -> repository
                    .movimentos(empresaId, EnumSet.allOf(TipoMovimentoEstoque.class), inicio, fim, depositoId, produtoId)
                    .stream().filter(m -> m.getLote() != null).map(ControleRelatorio::rastro).toList();
            case CONTROLE_NEGATIVOS -> repository.saldos(empresaId, depositoId, produtoId).stream()
                    .filter(s -> s.getQuantidade().signum() < 0)
                    .map(s -> linha("produtoId", s.getProdutoId(), "deposito", s.getDeposito().getNome(), "quantidade",
                            s.getQuantidade(), "ultimaMovimentacao", dia(s.getDataUltimaMovimentacao())))
                    .toList();
            case GESTAO_AUDITORIA -> auditoria(repository.movimentos(empresaId,
                    EnumSet.allOf(TipoMovimentoEstoque.class), inicio, fim, depositoId, produtoId));
            default -> throw new IllegalArgumentException(modelo.name());
        };
    }

    /** Contagem cega em andamento fica fora do relatório de quem não gerencia o inventário. */
    private List<InventarioFisicoItem> itensVisiveis(Long empresaId, Instant inicio, Instant fim, Long depositoId,
            Long produtoId) {
        return repository.itensInventario(empresaId, inicio, fim, depositoId, produtoId).stream()
                .filter(i -> !ContagemCega.oculta(i.getInventario().getTipo(), i.getInventario().getSituacao()))
                .toList();
    }

    private List<Map<String, Object>> inventarios(Long empresaId, List<InventarioFisicoItem> itens) {
        Map<String, BigDecimal> custos = repository.saldos(empresaId, null, null).stream().collect(Collectors.toMap(
                s -> s.getProdutoId() + ":" + s.getDeposito().getId(), SaldoEstoque::getCustoMedioPonderado));
        List<Map<String, Object>> linhas = new ArrayList<>();
        for (InventarioFisicoItem i : itens) {
            InventarioFisico v = i.getInventario();
            BigDecimal divergencia = i.getQuantidadeDivergencia();
            BigDecimal custo = custos.get(i.getProdutoId() + ":" + v.getDeposito().getId());
            linhas.add(linha("produtoId", i.getProdutoId(), "data", dia(v.getDataAbertura()), "inventario",
                    String.valueOf(v.getId()), "situacao", v.getSituacao().name(), "deposito",
                    v.getDeposito().getNome(), "lote", i.getLote() == null ? null : i.getLote().getCodigo(), "sistema",
                    i.getQuantidadeSistema(), "contada", i.getQuantidadeContada(), "divergencia", divergencia, "valor",
                    divergencia == null || custo == null ? null
                            : divergencia.multiply(custo).setScale(2, RoundingMode.HALF_UP)));
        }
        return linhas;
    }

    /** Acuracidade = itens contados sem divergência ÷ itens contados; sem contagem fica em branco. */
    static List<Map<String, Object>> acuracidade(List<InventarioFisicoItem> itens) {
        List<Map<String, Object>> linhas = new ArrayList<>();
        itens.stream()
                .collect(Collectors.groupingBy(InventarioFisicoItem::getInventario, LinkedHashMap::new,
                        Collectors.toList()))
                .forEach((v, doInventario) -> {
                    long contados = doInventario.stream().filter(i -> i.getQuantidadeContada() != null).count();
                    long divergentes = doInventario.stream().filter(
                            i -> i.getQuantidadeContada() != null && i.getQuantidadeDivergencia().signum() != 0)
                            .count();
                    linhas.add(linha("data", dia(v.getDataAbertura()), "inventario", String.valueOf(v.getId()), "tipo",
                            v.getTipo().name(), "deposito", v.getDeposito().getNome(), "itens",
                            BigDecimal.valueOf(doInventario.size()), "contados", BigDecimal.valueOf(contados),
                            "divergentes", BigDecimal.valueOf(divergentes), "acuracidade",
                            contados == 0 ? null
                                    : BigDecimal.valueOf((contados - divergentes) * 100)
                                            .divide(BigDecimal.valueOf(contados), 2, RoundingMode.HALF_UP)));
                });
        return linhas;
    }

    static Map<String, Object> validade(SaldoEstoqueLote s, LocalDate hoje) {
        Lote lote = s.getLote();
        LocalDate validade = lote.getDataValidade();
        return linha("produtoId", s.getProdutoId(), "deposito", s.getDeposito().getNome(), "lote", lote.getCodigo(),
                "validade", validade, "dias",
                validade == null ? null : BigDecimal.valueOf(ChronoUnit.DAYS.between(hoje, validade)), "situacao",
                validade != null && validade.isBefore(hoje) ? "VENCIDO" : lote.getSituacao().name(), "quantidade",
                s.getQuantidade());
    }

    private static Map<String, Object> rastro(EstoqueMovimento m) {
        return linha("produtoId", m.getProdutoId(), "lote", m.getLote().getCodigo(), "data", dia(m.getDataMovimento()),
                "validade", m.getLote().getDataValidade(), "tipo", m.getTipoMovimento().name(), "deposito",
                m.getDeposito().getNome(), "quantidade", m.getQuantidade(), "origem", m.getOrigemTipo().name(),
                "documento", m.getOrigemId() == null ? null : String.valueOf(m.getOrigemId()), "usuario",
                m.getCriadoPor());
    }

    static List<Map<String, Object>> auditoria(List<EstoqueMovimento> movimentos) {
        Map<String, Map<String, Object>> grupos = new LinkedHashMap<>();
        for (EstoqueMovimento m : movimentos) {
            Map<String, Object> g = grupos.computeIfAbsent(m.getCriadoPor() + "|" + m.getTipoMovimento(),
                    k -> linha("usuario", m.getCriadoPor(), "tipo", m.getTipoMovimento().name(), "lancamentos",
                            BigDecimal.ZERO, "quantidade", BigDecimal.ZERO, "valor", BigDecimal.ZERO));
            g.merge("lancamentos", BigDecimal.ONE, (a, b) -> ((BigDecimal) a).add((BigDecimal) b));
            g.merge("quantidade", m.getQuantidade(), (a, b) -> ((BigDecimal) a).add((BigDecimal) b));
            if (m.getCustoUnitario() != null) {
                g.merge("valor", m.getQuantidade().multiply(m.getCustoUnitario()).setScale(2, RoundingMode.HALF_UP),
                        (a, b) -> ((BigDecimal) a).add((BigDecimal) b));
            }
            g.put("ultimo", dia(m.getDataMovimento())); // consulta já vem em ordem de data
        }
        return new ArrayList<>(grupos.values());
    }

    private static Map<String, Object> linha(Object... pares) {
        Map<String, Object> linha = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            linha.put((String) pares[i], pares[i + 1]);
        }
        return linha;
    }

    private static LocalDate dia(Instant instante) {
        return instante == null ? null : LocalDate.ofInstant(instante, ZoneOffset.UTC);
    }
}
