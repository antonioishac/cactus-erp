package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.FidelidadeDtos;
import br.com.cactusdigital.erp.loja.entity.ClienteLoja;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoAssinatura;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fidelidade, cashback e indicação. Pontos, selos e crédito (R$) ficam em {@code fidelidade_conta}; toda mudança é um
 * INSERT no extrato e só acontece com a conta travada ({@code FOR UPDATE}), o que impede gastar o mesmo saldo duas
 * vezes. A chave única por lançamento torna ganho e estorno idempotentes. Valores sempre calculados aqui.
 */
@Service
public class FidelidadeService {

    private static final String PONTOS = "PONTOS";
    private static final String SELOS = "SELOS";
    private static final String CREDITO = "CREDITO";
    /** O pedido pago com saldo ainda precisa de um valor mínimo para o meio de pagamento. */
    private static final BigDecimal TOTAL_MINIMO = BigDecimal.ONE;
    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final SecureRandom SORTEIO = new SecureRandom();
    private static final String ALFABETO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final JdbcTemplate jdbc;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;
    private final ContaClienteService contaCliente;

    public FidelidadeService(JdbcTemplate jdbc, LojaRepository lojaRepository, EscopoLoja escopo,
            @Lazy @Autowired ContaClienteService contaCliente) {
        this.jdbc = jdbc;
        this.lojaRepository = lojaRepository;
        this.escopo = escopo;
        this.contaCliente = contaCliente;
    }

    private record Carteira(long pontos, int selos, BigDecimal credito, String codigo, Long indicadoPor, boolean indicacaoPaga) {}

    // ---- programa (admin) ----

    @Transactional(readOnly = true)
    public FidelidadeDtos.Programa programa(Long lojaId) {
        escopo.exigir(lojaId);
        return ler(lojaId);
    }

    @Transactional
    public FidelidadeDtos.Programa salvar(Long lojaId, FidelidadeDtos.Programa p) {
        escopo.exigir(lojaId);
        jdbc.update("INSERT IGNORE INTO fidelidade_programa (loja_id) VALUES (?)", lojaId);
        jdbc.update("""
                UPDATE fidelidade_programa SET pontos_ativo=?, pontos_por_real=?, valor_ponto=?, resgate_minimo=?, selos_ativo=?,
                selos_necessarios=?, selo_pedido_minimo=?, selo_premio=?, cashback_ativo=?, cashback_percentual=?, indicacao_ativo=?,
                indicacao_bonus_indicador=?, indicacao_bonus_indicado=?, indicacao_pedido_minimo=?, indicacao_maximo=?,
                uso_maximo_percentual=? WHERE loja_id=?""",
                p.pontosAtivo(), p.pontosPorReal(), p.valorPonto(), p.resgateMinimo(), p.selosAtivo(), p.selosNecessarios(),
                p.seloPedidoMinimo(), p.seloPremio(), p.cashbackAtivo(), p.cashbackPercentual(), p.indicacaoAtivo(),
                p.indicacaoBonusIndicador(), p.indicacaoBonusIndicado(), p.indicacaoPedidoMinimo(), p.indicacaoMaximo(),
                p.usoMaximoPercentual(), lojaId);
        return ler(lojaId);
    }

    @Transactional(readOnly = true)
    public List<FidelidadeDtos.Conta> contas(Long lojaId) {
        escopo.exigir(lojaId);
        return jdbc.query("""
                SELECT c.id, c.nome, c.email, f.pontos, f.selos, f.credito FROM fidelidade_conta f
                JOIN cliente_loja c ON c.id = f.cliente_loja_id WHERE f.loja_id = ? ORDER BY f.credito DESC, f.pontos DESC LIMIT 200""",
                (r, i) -> new FidelidadeDtos.Conta(r.getLong(1), r.getString(2), r.getString(3), r.getLong(4), r.getInt(5),
                        r.getBigDecimal(6)), lojaId);
    }

    @Transactional(readOnly = true)
    public List<FidelidadeDtos.Lancamento> extrato(Long lojaId, Long clienteId) {
        escopo.exigir(lojaId);
        if (conta("SELECT COUNT(*) FROM cliente_loja WHERE id = ? AND loja_id = ?", clienteId, lojaId) == 0) {
            throw NotFoundException.of("Cliente", clienteId);
        }
        return lancamentos(clienteId);
    }

    // ---- vitrine ----

    @Transactional(readOnly = true)
    public FidelidadeDtos.Programa programaPublico(String subdominio) {
        return ler(loja(subdominio).getId());
    }

    @Transactional
    public FidelidadeDtos.Saldo saldo(String subdominio, String sessao) {
        Long lojaId = loja(subdominio).getId();
        return saldoDe(lojaId, comprador(lojaId, sessao));
    }

    @Transactional
    public FidelidadeDtos.Saldo resgatar(String subdominio, String sessao, long pontos) {
        Long lojaId = loja(subdominio).getId();
        Long clienteId = comprador(lojaId, sessao);
        FidelidadeDtos.Programa p = ler(lojaId);
        Carteira c = travar(lojaId, clienteId);
        BigDecimal valor = p.valorPonto().multiply(BigDecimal.valueOf(pontos)).setScale(2, RoundingMode.DOWN);
        if (!p.pontosAtivo() || pontos < p.resgateMinimo() || pontos > c.pontos() || valor.signum() <= 0) {
            throw new BusinessException(LojaVirtualErrorCode.RESGATE_INVALIDO);
        }
        String chave = "RESGATE:" + UUID.randomUUID();
        lancar(clienteId, PONTOS, BigDecimal.valueOf(-pontos), "RESGATE", null, chave + ":P", "Pontos trocados por crédito");
        lancar(clienteId, CREDITO, valor, "RESGATE", null, chave + ":C", "Crédito da troca de pontos");
        return saldoDe(lojaId, clienteId);
    }

    // ---- checkout ----

    /**
     * Quanto do saldo pode abater este pedido; trava a carteira até o fim da transação. Só o comprador logado gasta,
     * e só o próprio saldo (o e-mail digitado no checkout não prova posse).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public BigDecimal reservar(Long lojaId, ClienteLoja cliente, String sessao, BigDecimal mercadoria, BigDecimal total) {
        if (!comprador(lojaId, sessao).equals(cliente.getId())) {
            throw new BusinessException(LojaVirtualErrorCode.ACESSO_INVALIDO);
        }
        FidelidadeDtos.Programa p = ler(lojaId);
        if (!p.algumAtivo()) {
            return BigDecimal.ZERO;
        }
        BigDecimal teto = mercadoria.multiply(BigDecimal.valueOf(p.usoMaximoPercentual())).divide(CEM, 2, RoundingMode.DOWN)
                .min(total.subtract(TOTAL_MINIMO).setScale(2, RoundingMode.DOWN));
        return travar(lojaId, cliente.getId()).credito().min(teto).max(BigDecimal.ZERO);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void debitar(Pedido pedido, BigDecimal valor) {
        lancar(pedido.getClienteLoja().getId(), CREDITO, valor.negate(), "USO", pedido.getId(), "USO:" + pedido.getId(),
                "Saldo usado no pedido " + pedido.getId());
    }

    /**
     * Liga o comprador a quem o indicou, na primeira compra. Autoindicação é barrada por conta, e-mail, telefone, CPF
     * e endereço de entrega.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void indicar(Pedido pedido, String codigo) {
        Long lojaId = pedido.getLojaId();
        ClienteLoja novo = pedido.getClienteLoja();
        if (!ler(lojaId).indicacaoAtivo()) {
            throw invalida();
        }
        List<Long> donos = jdbc.queryForList("SELECT cliente_loja_id FROM fidelidade_conta WHERE loja_id = ? AND codigo_indicacao = ?",
                Long.class, lojaId, codigo.trim().toUpperCase(Locale.ROOT));
        String fone = digitos(novo.getTelefone());
        String cpf = digitos(novo.getCpf());
        if (donos.isEmpty() || donos.get(0).equals(novo.getId()) || fone.isEmpty() && cpf.isEmpty()) {
            throw invalida();
        }
        Long dono = donos.get(0);
        Long indicadoPor = travar(lojaId, novo.getId()).indicadoPor();
        if (indicadoPor != null && !indicadoPor.equals(dono) || conta(
                "SELECT COUNT(*) FROM pedido WHERE cliente_loja_id = ? AND id <> ? AND situacao <> 'CANCELADO'",
                novo.getId(), pedido.getId()) > 0) {
            throw invalida();
        }
        String emailNovo = email(novo.getEmail());
        boolean mesmaPessoa = jdbc.query("SELECT id, email, telefone, cpf FROM cliente_loja WHERE loja_id = ? AND id <> ?",
                (r, i) -> !fone.isEmpty() && fone.equals(digitos(r.getString(3)))
                        || !cpf.isEmpty() && cpf.equals(digitos(r.getString(4)))
                        || r.getLong(1) == dono && email(r.getString(2)).equals(emailNovo),
                lojaId, novo.getId()).contains(true);
        boolean mesmoEndereco = pedido.getCepEntrega() != null && pedido.getNumeroEntrega() != null && conta(
                "SELECT COUNT(*) FROM pedido WHERE cliente_loja_id = ? AND cep_entrega = ? AND numero_entrega = ?",
                dono, pedido.getCepEntrega(), pedido.getNumeroEntrega()) > 0;
        if (mesmaPessoa || mesmoEndereco) {
            throw invalida();
        }
        jdbc.update("UPDATE fidelidade_conta SET indicado_por = ? WHERE cliente_loja_id = ?", dono, novo.getId());
    }

    // ---- ciclo do pedido ----

    /** Ganhos só na entrega, sobre a mercadoria paga com dinheiro (sem frete, juros, desconto e saldo). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void pedidoEntregue(Pedido pedido) {
        FidelidadeDtos.Programa p = ler(pedido.getLojaId());
        if (!p.algumAtivo()) {
            return;
        }
        Long clienteId = pedido.getClienteLoja().getId();
        BigDecimal base = pedido.getValorTotalSemJuros()
                .subtract(pedido.getValorFrete() == null ? BigDecimal.ZERO : pedido.getValorFrete()).max(BigDecimal.ZERO);
        Carteira c = travar(pedido.getLojaId(), clienteId);
        Long id = pedido.getId();
        base = base.subtract(base.multiply(fracaoDevolvida(id))).setScale(2, RoundingMode.DOWN).max(BigDecimal.ZERO);
        if (p.pontosAtivo()) {
            lancar(clienteId, PONTOS, base.multiply(p.pontosPorReal()).setScale(0, RoundingMode.DOWN), "GANHO", id,
                    "PONTOS:" + id, "Pontos do pedido " + id);
        }
        if (p.cashbackAtivo()) {
            lancar(clienteId, CREDITO, base.multiply(p.cashbackPercentual()).divide(CEM, 2, RoundingMode.DOWN), "GANHO", id,
                    "CASHBACK:" + id, "Cashback do pedido " + id);
        }
        if (p.selosAtivo() && base.signum() > 0 && base.compareTo(p.seloPedidoMinimo()) >= 0
                && lancar(clienteId, SELOS, BigDecimal.ONE, "GANHO", id, "SELO:" + id, "Selo do pedido " + id)
                && c.selos() + 1 >= p.selosNecessarios()) {
            lancar(clienteId, SELOS, BigDecimal.valueOf(-p.selosNecessarios()), "CARTAO", id, "CARTAO:" + id, "Cartão completo");
            lancar(clienteId, CREDITO, p.seloPremio(), "CARTAO", id, "PREMIO:" + id, "Prêmio do cartão de selos");
        }
        if (p.indicacaoAtivo() && c.indicadoPor() != null && !c.indicacaoPaga()
                && base.compareTo(p.indicacaoPedidoMinimo()) >= 0) {
            jdbc.update("UPDATE fidelidade_conta SET indicacao_paga = TRUE WHERE cliente_loja_id = ?", clienteId);
            travar(pedido.getLojaId(), c.indicadoPor());
            // contador na carteira travada: um COUNT leria a foto antiga e entregas simultâneas furariam o limite
            if (jdbc.update("UPDATE fidelidade_conta SET indicacoes_pagas = indicacoes_pagas + 1 "
                    + "WHERE cliente_loja_id = ? AND indicacoes_pagas < ?", c.indicadoPor(), p.indicacaoMaximo()) > 0) {
                lancar(clienteId, CREDITO, p.indicacaoBonusIndicado(), "INDICACAO", id, "INDICADO:" + id, "Bônus por ter sido indicado");
                lancar(c.indicadoPor(), CREDITO, p.indicacaoBonusIndicador(), "INDICACAO", id, "INDICOU:" + id, "Bônus por indicar um amigo");
            }
        }
    }

    /**
     * Cancelamento ou devolução: devolve o saldo usado e desfaz os ganhos, na proporção {@code fracao} do pedido. Selos
     * e indicação só voltam na devolução inteira. O saldo pode ficar negativo se o ganho já foi gasto.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void estornar(Pedido pedido, BigDecimal fracao, String motivo) {
        boolean inteiro = fracao.compareTo(BigDecimal.ONE) >= 0;
        record Linha(long cliente, String carteira, BigDecimal valor, String origem, String chave) {}
        List<Linha> linhas = jdbc.query("""
                SELECT cliente_loja_id, carteira, valor, origem, chave FROM fidelidade_lancamento
                WHERE pedido_id = ? AND origem <> 'ESTORNO' ORDER BY cliente_loja_id, id""",
                (r, i) -> new Linha(r.getLong(1), r.getString(2), r.getBigDecimal(3), r.getString(4), r.getString(5)), pedido.getId());
        for (Linha l : linhas) {
            boolean proporcional = !SELOS.equals(l.carteira()) && ("USO".equals(l.origem()) || "GANHO".equals(l.origem()));
            if (!inteiro && !proporcional) {
                continue;
            }
            travar(pedido.getLojaId(), l.cliente());
            BigDecimal valor = l.valor().negate().multiply(fracao.min(BigDecimal.ONE))
                    .setScale(PONTOS.equals(l.carteira()) ? 0 : 2, RoundingMode.HALF_UP);
            lancar(l.cliente(), l.carteira(), valor, "ESTORNO", pedido.getId(), "ESTORNO:" + l.chave(),
                    motivo + " do pedido " + pedido.getId());
        }
    }

    /** Exclusão de conta (LGPD): zera a carteira e solta o código. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void esquecer(Long lojaId, Long clienteId) {
        Carteira c = travar(lojaId, clienteId);
        String chave = "EXCLUSAO:" + UUID.randomUUID();
        lancar(clienteId, PONTOS, BigDecimal.valueOf(-c.pontos()), "EXCLUSAO", null, chave + ":P", "Conta excluída");
        lancar(clienteId, SELOS, BigDecimal.valueOf(-c.selos()), "EXCLUSAO", null, chave + ":S", "Conta excluída");
        lancar(clienteId, CREDITO, c.credito().negate(), "EXCLUSAO", null, chave + ":C", "Conta excluída");
        jdbc.update("UPDATE fidelidade_conta SET codigo_indicacao = NULL WHERE cliente_loja_id = ?", clienteId);
    }

    // ---- apoio ----

    /** Parte da mercadoria já devolvida (devolução parcial concluída antes da confirmação da entrega). */
    private BigDecimal fracaoDevolvida(Long pedidoId) {
        BigDecimal f = jdbc.queryForObject("""
                SELECT SUM(i.valor_total * di.quantidade / i.quantidade / p.valor_subtotal)
                FROM devolucao d JOIN devolucao_item di ON di.devolucao_id = d.id
                JOIN item_pedido i ON i.id = di.item_pedido_id JOIN pedido p ON p.id = i.pedido_id
                WHERE d.pedido_id = ? AND d.situacao = 'CONCLUIDA' AND d.forma_reembolso <> 'TROCA'""", BigDecimal.class, pedidoId);
        return f == null ? BigDecimal.ZERO : f.min(BigDecimal.ONE);
    }

    private FidelidadeDtos.Saldo saldoDe(Long lojaId, Long clienteId) {
        FidelidadeDtos.Programa p = ler(lojaId);
        Carteira c = travar(lojaId, clienteId);
        String codigo = c.codigo();
        if (codigo == null && p.indicacaoAtivo()) {
            codigo = novoCodigo();
            jdbc.update("UPDATE fidelidade_conta SET codigo_indicacao = ? WHERE cliente_loja_id = ?", codigo, clienteId);
        }
        return new FidelidadeDtos.Saldo(p, c.pontos(), c.selos(), c.credito(), p.indicacaoAtivo() ? codigo : null,
                lancamentos(clienteId));
    }

    private FidelidadeDtos.Programa ler(Long lojaId) {
        return jdbc.query("SELECT * FROM fidelidade_programa WHERE loja_id = ?",
                (r, i) -> new FidelidadeDtos.Programa(r.getBoolean("pontos_ativo"), r.getBigDecimal("pontos_por_real"),
                        r.getBigDecimal("valor_ponto"), r.getInt("resgate_minimo"), r.getBoolean("selos_ativo"),
                        r.getInt("selos_necessarios"), r.getBigDecimal("selo_pedido_minimo"), r.getBigDecimal("selo_premio"),
                        r.getBoolean("cashback_ativo"), r.getBigDecimal("cashback_percentual"), r.getBoolean("indicacao_ativo"),
                        r.getBigDecimal("indicacao_bonus_indicador"), r.getBigDecimal("indicacao_bonus_indicado"),
                        r.getBigDecimal("indicacao_pedido_minimo"), r.getInt("indicacao_maximo"), r.getInt("uso_maximo_percentual")),
                lojaId).stream().findFirst()
                .orElseGet(() -> new FidelidadeDtos.Programa(false, BigDecimal.ONE, new BigDecimal("0.05"), 100, false, 10,
                        BigDecimal.ZERO, BigDecimal.ZERO, false, BigDecimal.ZERO, false, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, 20, 100));
    }

    /** Cria a carteira se preciso e a trava; a leitura com trava enxerga o último saldo confirmado. */
    private Carteira travar(Long lojaId, Long clienteId) {
        // ON DUPLICATE trava a linha existente em modo exclusivo; INSERT IGNORE travava compartilhado e causava deadlock
        jdbc.update("INSERT INTO fidelidade_conta (cliente_loja_id, loja_id) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE loja_id = loja_id", clienteId, lojaId);
        return jdbc.queryForObject("""
                SELECT pontos, selos, credito, codigo_indicacao, indicado_por, indicacao_paga FROM fidelidade_conta
                WHERE cliente_loja_id = ? FOR UPDATE""",
                (r, i) -> new Carteira(r.getLong(1), r.getInt(2), r.getBigDecimal(3), r.getString(4),
                        r.getObject(5) == null ? null : r.getLong(5), r.getBoolean(6)), clienteId);
    }

    /** Lançamento + saldo, com a carteira já travada. {@code false} se a chave já existe ou o valor é zero. */
    private boolean lancar(Long clienteId, String carteira, BigDecimal valor, String origem, Long pedidoId, String chave,
            String descricao) {
        // a chave única decide a repetição (um SELECT FOR UPDATE de chave ausente trava o intervalo e gera deadlock)
        if (valor.signum() == 0 || jdbc.update("""
                INSERT IGNORE INTO fidelidade_lancamento (cliente_loja_id, carteira, valor, origem, pedido_id, chave, descricao, criado_em)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                clienteId, carteira, valor, origem, pedidoId, chave, descricao, Timestamp.from(Instant.now())) == 0) {
            return false;
        }
        String coluna = switch (carteira) {
            case PONTOS -> "pontos";
            case SELOS -> "selos";
            default -> "credito";
        };
        jdbc.update("UPDATE fidelidade_conta SET " + coluna + " = " + coluna + " + ? WHERE cliente_loja_id = ?", valor, clienteId);
        return true;
    }

    private List<FidelidadeDtos.Lancamento> lancamentos(Long clienteId) {
        return jdbc.query("""
                SELECT carteira, valor, descricao, pedido_id, criado_em FROM fidelidade_lancamento
                WHERE cliente_loja_id = ? ORDER BY id DESC LIMIT 100""",
                (r, i) -> new FidelidadeDtos.Lancamento(r.getString(1), r.getBigDecimal(2), r.getString(3),
                        r.getObject(4) == null ? null : r.getLong(4), r.getTimestamp(5).toInstant()), clienteId);
    }

    private int conta(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private Long comprador(Long lojaId, String sessao) {
        return contaCliente.clienteDaSessao(lojaId, sessao)
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.ACESSO_INVALIDO));
    }

    private Loja loja(String subdominio) {
        return lojaRepository.findBySubdominioAndSituacaoAndSituacaoAssinatura(
                        subdominio.toLowerCase(Locale.ROOT), Situacao.ATIVO, SituacaoAssinatura.ATIVA)
                .orElseThrow(() -> NotFoundException.of("Loja", subdominio));
    }

    private static String novoCodigo() {
        StringBuilder s = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            s.append(ALFABETO.charAt(SORTEIO.nextInt(ALFABETO.length())));
        }
        return s.toString();
    }

    private static String digitos(String v) {
        return v == null ? "" : v.replaceAll("\\D", "");
    }

    /** Ignora o sufixo {@code +algo} e os pontos do Gmail, truques comuns de autoindicação. */
    private static String email(String v) {
        String e = v.trim().toLowerCase(Locale.ROOT).replaceAll("\\+[^@]*@", "@");
        int arroba = e.indexOf('@');
        return e.endsWith("@gmail.com") ? e.substring(0, arroba).replace(".", "") + e.substring(arroba) : e;
    }

    private static BusinessException invalida() {
        return new BusinessException(LojaVirtualErrorCode.INDICACAO_INVALIDA);
    }
}
