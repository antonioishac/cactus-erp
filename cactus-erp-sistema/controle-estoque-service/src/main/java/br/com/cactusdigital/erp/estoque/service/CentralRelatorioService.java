package br.com.cactusdigital.erp.estoque.service;

import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.data;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.moeda;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.numero;
import static br.com.cactusdigital.erp.common.report.ColunaRelatorio.texto;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import br.com.cactusdigital.erp.common.report.ColunaRelatorio;
import br.com.cactusdigital.erp.common.report.ConsultaRelatorio;
import br.com.cactusdigital.erp.common.report.MotorRelatorio;
import br.com.cactusdigital.erp.common.report.ResultadoRelatorio;
import br.com.cactusdigital.erp.estoque.dto.CentralRelatorioRequest;
import br.com.cactusdigital.erp.estoque.entity.EstoqueMovimento;
import br.com.cactusdigital.erp.estoque.entity.MetodoCusteio;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.repository.CentralRelatorioRepository;
import br.com.cactusdigital.erp.estoque.repository.ConfiguracaoEstoqueEmpresaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Relatórios de posição e movimento (REL-03; reposição e giro no REL-04) sobre o motor do {@code common.report}. */
@Service
@RequiredArgsConstructor
public class CentralRelatorioService {

    public enum Modelo {
        POSICAO_SALDO("Posição", "Saldo atual e valorização", false, false, null),
        POSICAO_SALDO_DATA("Posição", "Saldo em data", false, true, null),
        POSICAO_DISPONIBILIDADE("Posição", "Reservado x disponível", false, false, null),
        MOVIMENTO_FICHA("Movimento", "Ficha de movimentação", true, false, EnumSet.allOf(TipoMovimentoEstoque.class)),
        MOVIMENTO_ENTRADAS("Movimento", "Entradas", true, false, EnumSet.of(TipoMovimentoEstoque.ENTRADA)),
        MOVIMENTO_SAIDAS("Movimento", "Saídas", true, false, EnumSet.of(TipoMovimentoEstoque.SAIDA)),
        MOVIMENTO_AJUSTES("Movimento", "Ajustes", true, false, EnumSet.of(TipoMovimentoEstoque.AJUSTE)),
        MOVIMENTO_PERDAS("Movimento", "Perdas", true, false, EnumSet.of(TipoMovimentoEstoque.PERDA)),
        MOVIMENTO_TRANSFERENCIAS("Movimento", "Transferências", true, false,
                EnumSet.of(TipoMovimentoEstoque.TRANSFERENCIA_SAIDA, TipoMovimentoEstoque.TRANSFERENCIA_ENTRADA)),
        MOVIMENTO_DEVOLUCOES("Movimento", "Devoluções", true, false, EnumSet.of(TipoMovimentoEstoque.DEVOLUCAO)),
        REPOSICAO_ABAIXO_MINIMO("Reposição", "Abaixo do ponto de pedido", false, false, null),
        REPOSICAO_SUGESTAO("Reposição", "Sugestão de compra e cobertura", false, false, null),
        REPOSICAO_RUPTURA("Reposição", "Previsão de ruptura", false, false, null),
        GIRO_VENDIDOS("Giro", "Mais e menos vendidos, ABC/XYZ e giro", true, false, null),
        GIRO_PARADOS("Giro", "Estoque parado", false, false, null),
        GIRO_SAZONALIDADE("Giro", "Saídas por mês (sazonalidade)", true, false, null),
        GIRO_HORA("Giro", "Saídas por hora", true, false, null),
        CONTROLE_INVENTARIOS("Controle", "Inventários e divergências", true, false, null),
        CONTROLE_ACURACIDADE("Controle", "Acuracidade dos inventários", true, false, null),
        CONTROLE_LOTE_VALIDADE("Controle", "Lotes e validade", false, false, null),
        CONTROLE_RASTREABILIDADE("Controle", "Rastreabilidade por lote", true, false, null),
        CONTROLE_NEGATIVOS("Controle", "Saldos negativos", false, false, null),
        GESTAO_AUDITORIA("Gestão", "Auditoria por usuário", true, false, null);

        private final String grupo;
        private final String titulo;
        private final boolean usaPeriodo;
        private final boolean usaDataBase;
        private final Set<TipoMovimentoEstoque> tipos;

        Modelo(String grupo, String titulo, boolean usaPeriodo, boolean usaDataBase, Set<TipoMovimentoEstoque> tipos) {
            this.grupo = grupo;
            this.titulo = titulo;
            this.usaPeriodo = usaPeriodo;
            this.usaDataBase = usaDataBase;
            this.tipos = tipos;
        }

        public String grupo() {
            return grupo;
        }

        public String titulo() {
            return titulo;
        }

        public boolean usaPeriodo() {
            return usaPeriodo;
        }

        public boolean usaDataBase() {
            return usaDataBase;
        }

        boolean giroOuReposicao() {
            return ordinal() >= REPOSICAO_ABAIXO_MINIMO.ordinal() && ordinal() <= GIRO_HORA.ordinal();
        }

        boolean controle() {
            return ordinal() >= CONTROLE_INVENTARIOS.ordinal();
        }

        public List<ColunaRelatorio> colunas() {
            if (giroOuReposicao()) {
                return GiroReposicaoRelatorio.colunas(this);
            }
            if (controle()) {
                return ControleRelatorio.colunas(this);
            }
            ColunaRelatorio produto = texto("produto", "Produto");
            ColunaRelatorio deposito = texto("deposito", "Depósito");
            if (usaPeriodo) {
                return List.of(data("data", "Data"), produto, deposito, texto("tipo", "Tipo"), texto("lote", "Lote"),
                        numero("quantidade", "Quantidade", true), numero("saldoAnterior", "Saldo anterior", false),
                        numero("saldoNovo", "Saldo novo", false),
                        moeda("custoUnitario", "Custo unitário", false).comoSigilosa(),
                        moeda("valor", "Valor", true).comoSigilosa(), texto("origem", "Origem"),
                        texto("documento", "Documento"), texto("usuario", "Usuário"),
                        texto("observacao", "Observação"));
            }
            List<ColunaRelatorio> colunas = new ArrayList<>(List.of(produto, deposito,
                    texto("tipoDeposito", "Tipo de depósito"), numero("quantidade", "Quantidade", true)));
            if (!usaDataBase) {
                colunas.add(numero("reservado", "Reservado", true));
                colunas.add(numero("bloqueado", "Bloqueado", true));
                colunas.add(numero("disponivel", "Disponível", true));
                colunas.add(data("ultimaMovimentacao", "Última movimentação"));
            }
            colunas.add(moeda("custoMedio", "Custo médio", false).comoSigilosa());
            colunas.add(moeda("valor", "Valor em estoque", true).comoSigilosa());
            return colunas;
        }
    }

    public record Execucao(ResultadoRelatorio resultado, String filtros) {
    }

    private static final DateTimeFormatter BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final CentralRelatorioRepository repository;
    private final RelatorioEstoqueNomesService nomes;
    private final ConfiguracaoEstoqueEmpresaRepository configuracoes;

    private final GiroReposicaoRelatorio giroReposicao;
    private final ControleRelatorio controle;

    @Value("${cactus.relatorios.periodo-maximo-dias:366}")
    private long periodoMaximoDias = 366;

    @Transactional(readOnly = true)
    public Execucao executar(Modelo modelo, CentralRelatorioRequest pedido, Long empresaId, boolean podeVerCusto) {
        if (empresaId == null) {
            throw invalido("Selecione uma empresa para emitir o relatório.");
        }
        List<String> filtros = new ArrayList<>();
        List<Map<String, Object>> linhas = new ArrayList<>();
        List<Long> produtos = new ArrayList<>();
        if (modelo.usaPeriodo) {
            LocalDate inicio = pedido.dataInicio();
            LocalDate fim = pedido.dataFim();
            if (inicio == null || fim == null || fim.isBefore(inicio)) {
                throw invalido("Informe um período válido.");
            }
            if (ChronoUnit.DAYS.between(inicio, fim) >= periodoMaximoDias) {
                throw invalido("O período máximo é de " + periodoMaximoDias + " dias.");
            }
            filtros.add("Período " + inicio.format(BR) + " a " + fim.format(BR));
        }
        if (modelo.giroOuReposicao()) {
            if (pedido.depositoId() != null && modelo != Modelo.REPOSICAO_ABAIXO_MINIMO) {
                throw invalido("Este relatório é consolidado por empresa: remova o filtro de depósito.");
            }
            filtros.add(premissa(modelo));
            for (Map<String, Object> linha : giroReposicao.linhas(modelo, empresaId, pedido.depositoId(),
                    pedido.dataInicio(), pedido.dataFim())) {
                Long id = (Long) linha.get("produtoId");
                if (pedido.produtoId() == null || pedido.produtoId().equals(id)) {
                    produtos.add(id);
                    linhas.add(linha);
                }
            }
        } else if (modelo.controle()) {
            for (Map<String, Object> linha : controle.linhas(modelo, empresaId, pedido.depositoId(),
                    pedido.produtoId(), modelo.usaPeriodo ? instante(pedido.dataInicio()) : null,
                    modelo.usaPeriodo ? instante(pedido.dataFim().plusDays(1)) : null)) {
                if (linha.get("produtoId") != null) {
                    produtos.add((Long) linha.get("produtoId"));
                }
                linhas.add(linha);
            }
        } else if (modelo.usaPeriodo) {
            for (EstoqueMovimento m : repository.movimentos(empresaId, modelo.tipos, instante(pedido.dataInicio()),
                    instante(pedido.dataFim().plusDays(1)), pedido.depositoId(), pedido.produtoId())) {
                produtos.add(m.getProdutoId());
                linhas.add(linhaMovimento(m));
            }
        } else if (modelo.usaDataBase) {
            LocalDate base = pedido.dataFim();
            if (base == null) {
                throw invalido("Informe a data da posição.");
            }
            filtros.add("Posição em " + base.format(BR));
            boolean fifo = configuracoes.findByEmpresaId(empresaId)
                    .map(c -> c.getMetodoCusteio() == MetodoCusteio.FIFO).orElse(false);
            filtros.add("Custo por " + (fifo ? "FIFO (PEPS)" : "média ponderada"));
            // Recalculado pelos movimentos desde o início, nunca pelo saldo atual.
            Map<String, Posicao> posicoes = new LinkedHashMap<>();
            for (EstoqueMovimento m : repository.movimentos(empresaId, EnumSet.allOf(TipoMovimentoEstoque.class),
                    Instant.EPOCH, instante(base.plusDays(1)), pedido.depositoId(), pedido.produtoId())) {
                posicoes.computeIfAbsent(m.getProdutoId() + ":" + m.getDeposito().getId(), k -> new Posicao())
                        .aplicar(m);
            }
            for (Posicao p : posicoes.values()) {
                produtos.add(p.ultimo.getProdutoId());
                Map<String, Object> linha = new LinkedHashMap<>();
                linha.put("produtoId", p.ultimo.getProdutoId());
                linha.put("deposito", p.ultimo.getDeposito().getNome());
                linha.put("tipoDeposito", p.ultimo.getDeposito().getTipo().name());
                linha.put("quantidade", p.quantidade);
                linha.put("custoMedio", fifo ? p.custoFifo() : p.custoMedio);
                linha.put("valor", fifo ? p.valorFifo() : valor(p.quantidade, p.custoMedio));
                linhas.add(linha);
            }
        } else {
            for (SaldoEstoque s : repository.saldos(empresaId, pedido.depositoId(), pedido.produtoId())) {
                if (modelo == Modelo.POSICAO_DISPONIBILIDADE && s.getQuantidadeReservada().signum() == 0
                        && s.getQuantidadeBloqueada().signum() == 0) {
                    continue;
                }
                produtos.add(s.getProdutoId());
                linhas.add(linhaSaldo(s));
            }
        }
        Map<Long, String> resolvidos = nomes.nomesProdutos(produtos);
        for (Map<String, Object> linha : linhas) {
            Long id = (Long) linha.get("produtoId");
            if (id != null) {
                linha.put("produto", resolvidos.getOrDefault(id, "#" + id));
            }
        }
        if (pedido.depositoId() != null && !linhas.isEmpty()) {
            filtros.add("Depósito " + linhas.getFirst().get("deposito"));
        }
        ConsultaRelatorio consulta = pedido.consulta() != null ? pedido.consulta()
                : new ConsultaRelatorio(null, null, null, null);
        return new Execucao(MotorRelatorio.executar(modelo.colunas(), linhas, consulta, podeVerCusto),
                String.join("; ", filtros));
    }

    private static String premissa(Modelo modelo) {
        return switch (modelo) {
            case REPOSICAO_ABAIXO_MINIMO -> "Saldo e parâmetros atuais (sem descontar pedidos em aberto)";
            case REPOSICAO_SUGESTAO -> "Consumo dos últimos " + GiroReposicaoRelatorio.DIAS_HISTORICO
                    + " dias, prazo de " + GiroReposicaoRelatorio.PRAZO_DIAS + " e cobertura de "
                    + GiroReposicaoRelatorio.COBERTURA_DIAS + " dias";
            case REPOSICAO_RUPTURA -> "Estimativa pelo consumo dos últimos " + GiroReposicaoRelatorio.DIAS_HISTORICO
                    + " dias";
            case GIRO_PARADOS -> "Sem saída há " + GiroReposicaoRelatorio.DIAS_HISTORICO + " dias";
            case GIRO_HORA -> "Hora do lançamento no estoque";
            default -> "Saídas líquidas de estornos e devoluções de venda";
        };
    }

    private static Map<String, Object> linhaSaldo(SaldoEstoque s) {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("produtoId", s.getProdutoId());
        linha.put("deposito", s.getDeposito().getNome());
        linha.put("tipoDeposito", s.getDeposito().getTipo().name());
        linha.put("quantidade", s.getQuantidade());
        linha.put("reservado", s.getQuantidadeReservada());
        linha.put("bloqueado", s.getQuantidadeBloqueada());
        linha.put("disponivel", s.getQuantidadeDisponivel());
        linha.put("ultimaMovimentacao", dia(s.getDataUltimaMovimentacao()));
        linha.put("custoMedio", s.getCustoMedioPonderado());
        linha.put("valor", valor(s.getQuantidade(), s.getCustoMedioPonderado()));
        return linha;
    }

    private static Map<String, Object> linhaMovimento(EstoqueMovimento m) {
        Map<String, Object> linha = new LinkedHashMap<>();
        linha.put("produtoId", m.getProdutoId());
        linha.put("data", dia(m.getDataMovimento()));
        linha.put("deposito", m.getDeposito().getNome());
        linha.put("tipo", m.getTipoMovimento().name());
        linha.put("lote", m.getLote() == null ? null : m.getLote().getCodigo());
        linha.put("quantidade", m.getQuantidade());
        linha.put("saldoAnterior", m.getQuantidadeAnterior());
        linha.put("saldoNovo", m.getQuantidadeNova());
        linha.put("custoUnitario", m.getCustoUnitario());
        linha.put("valor", m.getCustoUnitario() == null ? null : valor(m.getQuantidade(), m.getCustoUnitario()));
        linha.put("origem", m.getOrigemTipo().name());
        linha.put("documento", m.getOrigemId() == null ? null : String.valueOf(m.getOrigemId()));
        linha.put("usuario", m.getCriadoPor());
        linha.put("observacao", m.getObservacao());
        return linha;
    }

    /** Média ponderada refeita: só entradas com custo alteram a média. */
    static final class Posicao {
        BigDecimal quantidade = BigDecimal.ZERO;
        BigDecimal custoMedio = BigDecimal.ZERO;
        EstoqueMovimento ultimo;
        /** Camadas FIFO ainda em estoque, da mais antiga para a mais nova: {quantidade, custo}. */
        private final Deque<BigDecimal[]> camadas = new ArrayDeque<>();

        BigDecimal valorFifo() {
            if (quantidade.signum() <= 0 || camadas.isEmpty()) {
                return valor(quantidade, custoMedio);
            }
            return camadas.stream().map(c -> c[0].multiply(c[1])).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        BigDecimal custoFifo() {
            return quantidade.signum() <= 0 || camadas.isEmpty() ? custoMedio
                    : valorFifo().divide(quantidade, 6, RoundingMode.HALF_UP);
        }

        private void moverCamadas(BigDecimal delta, EstoqueMovimento m) {
            if (delta.signum() > 0) {
                // o que só cobre saldo negativo não vira camada
                BigDecimal sobra = delta.min(m.getQuantidadeNova().max(BigDecimal.ZERO));
                if (sobra.signum() > 0) {
                    camadas.addLast(new BigDecimal[] { sobra,
                            m.getCustoUnitario() != null ? m.getCustoUnitario() : custoMedio });
                }
                return;
            }
            BigDecimal restante = delta.negate();
            while (restante.signum() > 0 && !camadas.isEmpty()) {
                BigDecimal[] camada = camadas.peekFirst();
                BigDecimal usado = camada[0].min(restante);
                camada[0] = camada[0].subtract(usado);
                restante = restante.subtract(usado);
                if (camada[0].signum() == 0) {
                    camadas.removeFirst();
                }
            }
        }

        void aplicar(EstoqueMovimento m) {
            BigDecimal entrada = m.getQuantidadeNova().subtract(m.getQuantidadeAnterior());
            if (entrada.signum() > 0 && m.getCustoUnitario() != null) {
                BigDecimal anterior = m.getQuantidadeAnterior().max(BigDecimal.ZERO);
                custoMedio = anterior.multiply(custoMedio).add(entrada.multiply(m.getCustoUnitario()))
                        .divide(anterior.add(entrada), 6, RoundingMode.HALF_UP);
            }
            moverCamadas(entrada, m);
            quantidade = m.getQuantidadeNova();
            ultimo = m;
        }
    }

    private static BigDecimal valor(BigDecimal quantidade, BigDecimal custo) {
        return quantidade.multiply(custo).setScale(2, RoundingMode.HALF_UP);
    }

    private static LocalDate dia(Instant instante) {
        return instante == null ? null : LocalDate.ofInstant(instante, ZoneOffset.UTC);
    }

    private static Instant instante(LocalDate dia) {
        return dia.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static BusinessException invalido(String mensagem) {
        return new BusinessException(ErroComumCode.REQUISICAO_INVALIDA, mensagem);
    }
}
