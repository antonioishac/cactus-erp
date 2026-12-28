package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.ContaAberta;
import br.com.cactuserp.pdv.entity.ContaAbertaItem;
import br.com.cactuserp.pdv.entity.ContaAbertaParte;
import br.com.cactuserp.pdv.entity.ModoDivisaoConta;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.entity.PdvVendaCabecalho;
import br.com.cactuserp.pdv.entity.StatusContaAberta;
import br.com.cactuserp.pdv.entity.StatusParteConta;
import br.com.cactuserp.pdv.entity.TipoPagamento;
import br.com.cactuserp.pdv.repository.ContaAbertaParteRepository;
import br.com.cactuserp.pdv.repository.ContaAbertaRepository;
import br.com.cactuserp.pdv.repository.PdvVendaCabecalhoRepository;
import br.com.cactuserp.pdv.repository.TipoPagamentoRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Divisão de conta de mesa/comanda entre clientes.
 *
 * <p>Modelo (coerente com o fiscal: item vendido nunca duplica):
 * <ul>
 *   <li><b>Por itens</b> ({@link ModoDivisaoConta#I}): cada parte reserva itens (um item pertence a no máximo uma
 *       parte) e vira <b>cupom/NFC-e próprio</b>, pago no caixa com as formas que o cliente quiser (e troco).</li>
 *   <li><b>Partes iguais</b> ({@link ModoDivisaoConta#E}) e <b>valor livre</b> ({@link ModoDivisaoConta#V}): não há
 *       como atribuir item a pessoa, então cada parte é um <b>pagamento parcial</b> (forma + valor + troco por parte)
 *       e o restante da conta fecha num <b>único cupom</b> cujas formas de pagamento são as partes. A conta só fecha
 *       quando a soma das partes é exatamente o saldo.</li>
 *   <li>A taxa de serviço é rateada proporcionalmente ao valor dos itens da parte (a última absorve os centavos).</li>
 *   <li>O estado vive no banco: a divisão interrompida é retomada ao reabrir a conta.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class DivisaoContaService {

    private static final Logger LOGGER = LoggerFactory.getLogger(DivisaoContaService.class);

    private final ContaAbertaRepository contaRepository;
    private final ContaAbertaParteRepository parteRepository;
    private final TipoPagamentoRepository tipoPagamentoRepository;
    private final PdvVendaCabecalhoRepository cabecalhoRepository;
    private final ContaAbertaService contaService;
    private final CancelamentoVendaService cancelamentoService;

    public DivisaoContaService(ContaAbertaRepository contaRepository,
                               ContaAbertaParteRepository parteRepository,
                               TipoPagamentoRepository tipoPagamentoRepository,
                               PdvVendaCabecalhoRepository cabecalhoRepository,
                               ContaAbertaService contaService,
                               CancelamentoVendaService cancelamentoService) {
        this.contaRepository = contaRepository;
        this.parteRepository = parteRepository;
        this.tipoPagamentoRepository = tipoPagamentoRepository;
        this.cabecalhoRepository = cabecalhoRepository;
        this.contaService = contaService;
        this.cancelamentoService = cancelamentoService;
    }

    // ------------------------------------------------------------------ consulta

    public List<ContaAbertaParte> listarPartes(Long idConta) {
        return parteRepository.listarAtivas(idConta);
    }

    /** Valor da conta ainda não coberto por nenhuma parte ativa. */
    public BigDecimal saldoADividir(ContaAberta conta) {
        BigDecimal usado = parteRepository.listarAtivas(conta.getId()).stream()
                .map(ContaAbertaParte::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return conta.getValorTotal().subtract(usado).setScale(2, RoundingMode.HALF_UP);
    }

    /** O cupom é o de uma parte por itens em atendimento no caixa (paga só o que é dela, sem as partes E/V da mesa). */
    public boolean cupomEhDeParteEmAtendimento(Long idCupom) {
        return idCupom != null && parteRepository
                .findFirstByIdPdvVendaCabecalhoAndStatus(idCupom, StatusParteConta.A).isPresent();
    }

    /** Partes E/V já recebidas, na ordem — viram as linhas de pagamento do cupom de fechamento. */
    public List<ContaAbertaParte> pagamentosParciais(Long idConta) {
        List<ContaAbertaParte> r = new ArrayList<>();
        for (ContaAbertaParte p : parteRepository.listarAtivas(idConta)) {
            if (!p.ehPorItens() && p.getStatus() == StatusParteConta.Q) r.add(p);
        }
        return r;
    }

    // ------------------------------------------------------------------ criação

    /** (a) Por itens: reserva os itens marcados para um cliente. */
    @Transactional
    public ContaAbertaParte criarParteItens(Long idConta, String rotulo, Collection<Long> idsItens,
                                            PdvOperador operador) {
        ContaAberta conta = carregarAberta(idConta);
        if (idsItens == null || idsItens.isEmpty()) throw new IllegalArgumentException("Marque ao menos um item.");
        exigirSemParcialAtivo(conta, "Já há pagamento parcial (partes iguais/valor) nesta conta; "
                + "conclua-o ou estorne antes de dividir por itens.");

        List<ContaAbertaItem> escolhidos = new ArrayList<>();
        for (ContaAbertaItem it : conta.getItens()) {
            if (idsItens.contains(it.getId())) {
                if (!it.estaAtivoELivre()) {
                    throw new IllegalStateException("Item '" + it.getDescricao() + "' está cancelado ou já "
                            + "pertence a outra parte.");
                }
                escolhidos.add(it);
            }
        }
        if (escolhidos.size() != idsItens.size()) throw new IllegalArgumentException("Item não pertence à conta.");

        BigDecimal valorItens = escolhidos.stream().map(ContaAbertaItem::getValorTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        BigDecimal livreAntes = itensLivres(conta);
        boolean ultima = valorItens.compareTo(livreAntes) == 0;
        BigDecimal servico;
        if (!conta.cobraTaxaServico()) {
            servico = BigDecimal.ZERO.setScale(2);
        } else if (ultima) {
            // a última parte absorve os centavos: Σ serviço das partes = serviço da conta
            BigDecimal jaCobrado = parteRepository.listarAtivas(idConta).stream()
                    .map(ContaAbertaParte::getValorServico).reduce(BigDecimal.ZERO, BigDecimal::add);
            servico = conta.getValorTaxaServico().subtract(jaCobrado).setScale(2, RoundingMode.HALF_UP);
        } else {
            BigDecimal base = escolhidos.stream().filter(ContaAbertaItem::pagaTaxaServico)
                    .map(ContaAbertaItem::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            servico = DivisaoContaCalculador.taxaServico(base, conta.getTaxaServicoPercentual());
        }

        ContaAbertaParte parte = novaParte(conta, ModoDivisaoConta.I, rotulo, operador);
        parte.setValorItens(valorItens);
        parte.setValorServico(servico);
        parte.setValorTotal(valorItens.add(servico));
        parte = parteRepository.save(parte);
        for (ContaAbertaItem it : escolhidos) it.setIdContaAbertaParte(parte.getId());
        contaRepository.save(conta);
        LOGGER.info("Parte #{} (itens) criada na conta #{}: R$ {} + serviço R$ {}", parte.getId(), idConta,
                valorItens, servico);
        return parte;
    }

    /** (b) Partes iguais: N pessoas sobre o saldo, resto de centavos nas primeiras partes. */
    @Transactional
    public List<ContaAbertaParte> dividirIgualmente(Long idConta, int pessoas, PdvOperador operador) {
        ContaAberta conta = carregarAberta(idConta);
        // refaz a divisão igual ainda não recebida
        for (ContaAbertaParte p : parteRepository.listarAtivas(idConta)) {
            if (!p.ehPorItens()) {
                if (p.getStatus() == StatusParteConta.Q) {
                    throw new IllegalStateException("Já há parte recebida; estorne-a antes de refazer a divisão.");
                }
                p.setStatus(StatusParteConta.X);
                parteRepository.save(p);
            }
        }
        BigDecimal saldo = saldoADividir(conta);
        List<BigDecimal> valores = DivisaoContaCalculador.partesIguais(saldo, pessoas);
        conta.setNumeroPessoas(pessoas);
        contaRepository.save(conta);
        List<ContaAbertaParte> partes = new ArrayList<>();
        for (int i = 0; i < valores.size(); i++) {
            ContaAbertaParte p = novaParte(conta, ModoDivisaoConta.E, "Pessoa " + (i + 1), operador);
            p.setValorTotal(valores.get(i));
            partes.add(parteRepository.save(p));
        }
        return partes;
    }

    /** (c) Valor livre: uma parte de valor qualquer até o saldo. */
    @Transactional
    public ContaAbertaParte criarParteValor(Long idConta, String rotulo, BigDecimal valor, PdvOperador operador) {
        ContaAberta conta = carregarAberta(idConta);
        if (valor == null || valor.signum() <= 0) throw new IllegalArgumentException("Informe um valor positivo.");
        valor = valor.setScale(2, RoundingMode.HALF_UP);
        BigDecimal saldo = saldoADividir(conta);
        if (valor.compareTo(saldo) > 0) {
            throw new IllegalArgumentException("Valor maior que o saldo da conta (R$ " + saldo + ").");
        }
        ContaAbertaParte p = novaParte(conta, ModoDivisaoConta.V, rotulo, operador);
        p.setValorTotal(valor);
        return parteRepository.save(p);
    }

    // ------------------------------------------------------------------ pagamento da parte E/V

    /** (d) Registra como a parte E/V foi paga; o troco é por parte (só em forma que aceita troco). */
    @Transactional
    public ContaAbertaParte receberParte(Long idParte, Long idTipoPagamento, BigDecimal valorRecebido) {
        ContaAbertaParte p = parteRepository.findById(idParte)
                .orElseThrow(() -> new IllegalArgumentException("Parte não encontrada."));
        carregarAberta(p.getContaAberta().getId());
        if (p.ehPorItens()) throw new IllegalStateException("Parte por itens é paga no caixa, com cupom próprio.");
        if (p.getStatus() != StatusParteConta.P) throw new IllegalStateException("Parte já recebida ou encerrada.");
        TipoPagamento tipo = tipoPagamentoRepository.findById(idTipoPagamento)
                .orElseThrow(() -> new IllegalArgumentException("Forma de pagamento não encontrada."));
        BigDecimal recebido = valorRecebido != null ? valorRecebido.setScale(2, RoundingMode.HALF_UP)
                : p.getValorTotal();
        boolean aceitaTroco = tipo.ehDinheiro() || "S".equals(tipo.getPermiteTroco());
        if (!aceitaTroco && recebido.compareTo(p.getValorTotal()) != 0) {
            throw new IllegalArgumentException("Esta forma de pagamento não aceita troco: receba exatamente R$ "
                    + p.getValorTotal() + ".");
        }
        p.setValorTroco(DivisaoContaCalculador.troco(p.getValorTotal(), recebido));
        p.setValorRecebido(recebido);
        p.setIdTipoPagamento(tipo.getId());
        p.setStatus(StatusParteConta.Q);
        return parteRepository.save(p);
    }

    // ------------------------------------------------------------------ estorno

    /**
     * Estorna uma parte: libera os itens e devolve o valor ao saldo. Parte já faturada (cupom finalizado) exige o
     * cancelamento fiscal do cupom (gerente + justificativa); parte em atendimento no caixa deve ter o cupom cancelado
     * lá antes.
     */
    @Transactional
    public void estornarParte(Long idParte, PdvOperador operador, PdvOperador gerente, String justificativa) {
        ContaAbertaParte p = parteRepository.findById(idParte)
                .orElseThrow(() -> new IllegalArgumentException("Parte não encontrada."));
        ContaAberta conta = contaRepository.buscarComItens(p.getContaAberta().getId()).orElseThrow();
        switch (p.getStatus()) {
            case X -> throw new IllegalStateException("Parte já estornada.");
            case A -> throw new IllegalStateException("A parte está em atendimento no caixa: cancele o cupom lá "
                    + "(a parte volta sozinha para pendente) e estorne em seguida.");
            case F -> estornarParteFaturada(p, conta, operador, gerente, justificativa);
            default -> { /* P ou Q: nada fiscal a desfazer */ }
        }
        if (conta.getStatus() == StatusContaAberta.E) {
            throw new IllegalStateException("A conta está em fechamento no caixa.");
        }
        liberarItens(conta, p);
        p.setStatus(StatusParteConta.X);
        parteRepository.save(p);
        if (conta.getStatus() == StatusContaAberta.F) contaService.reabrir(conta);
        LOGGER.info("Parte #{} da conta #{} estornada por {}", idParte, conta.getId(),
                operador != null ? operador.getId() : "?");
    }

    private void estornarParteFaturada(ContaAbertaParte p, ContaAberta conta, PdvOperador operador,
                                       PdvOperador gerente, String justificativa) {
        if (!p.ehPorItens()) {
            throw new IllegalStateException("Parte paga junto no cupom de fechamento: estorne cancelando a venda "
                    + "inteira (Consulta de cupom).");
        }
        if (gerente == null) throw new IllegalArgumentException("Estorno de parte faturada exige gerente.");
        PdvVendaCabecalho cupom = cabecalhoRepository.findById(p.getIdPdvVendaCabecalho())
                .orElseThrow(() -> new IllegalStateException("Cupom da parte não encontrado."));
        cancelamentoService.cancelar(cupom, justificativa, operador, gerente);
    }

    private void liberarItens(ContaAberta conta, ContaAbertaParte p) {
        for (ContaAbertaItem it : conta.getItens()) {
            if (p.getId().equals(it.getIdContaAbertaParte())) it.setIdContaAbertaParte(null);
        }
        contaRepository.save(conta);
    }

    // ------------------------------------------------------------------ fechamento

    /**
     * Confere se a conta pode ser fechada no caixa. Itens livres vão para o cupom de fechamento; se há partes E/V,
     * todas precisam estar recebidas e somar exatamente o restante.
     */
    public void validarFechamento(ContaAberta conta) {
        List<ContaAbertaParte> partes = parteRepository.listarAtivas(conta.getId());
        for (ContaAbertaParte p : partes) {
            if (p.getStatus() == StatusParteConta.A) {
                throw new IllegalStateException("A parte '" + p.getRotulo() + "' está em atendimento no caixa.");
            }
        }
        BigDecimal parciais = BigDecimal.ZERO;
        boolean haParcial = false;
        for (ContaAbertaParte p : partes) {
            if (p.ehPorItens()) continue;
            haParcial = true;
            if (p.getStatus() != StatusParteConta.Q) {
                throw new IllegalStateException("A parte '" + p.getRotulo() + "' ainda não foi recebida.");
            }
            parciais = parciais.add(p.getValorTotal());
        }
        if (haParcial) {
            BigDecimal restante = restanteDoCupomFinal(conta);
            if (parciais.compareTo(restante) != 0) {
                throw new IllegalStateException("A soma das partes (R$ " + parciais + ") não fecha com o total "
                        + "restante da conta (R$ " + restante + ").");
            }
        }
    }

    /** Total do cupom de fechamento: conta menos o que já saiu em cupons de partes por itens. */
    public BigDecimal restanteDoCupomFinal(ContaAberta conta) {
        BigDecimal porItens = parteRepository.listarAtivas(conta.getId()).stream()
                .filter(ContaAbertaParte::ehPorItens)
                .map(ContaAbertaParte::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return conta.getValorTotal().subtract(porItens).setScale(2, RoundingMode.HALF_UP);
    }

    /** Taxa de serviço que cabe ao cupom de fechamento (a da conta menos a das partes por itens). */
    public BigDecimal servicoDoCupomFinal(ContaAberta conta) {
        BigDecimal porItens = parteRepository.listarAtivas(conta.getId()).stream()
                .filter(ContaAbertaParte::ehPorItens)
                .map(ContaAbertaParte::getValorServico).reduce(BigDecimal.ZERO, BigDecimal::add);
        return conta.getValorTaxaServico().subtract(porItens).setScale(2, RoundingMode.HALF_UP);
    }

    // ------------------------------------------------------------------ hooks do caixa

    /** Parte por itens importada no caixa (cupom aberto). */
    @Transactional
    public void marcarEmAtendimento(ContaAbertaParte p, Long idCupom) {
        if (p.getStatus() != StatusParteConta.P || !p.ehPorItens()) {
            throw new IllegalStateException("Só parte por itens pendente pode ir para o caixa.");
        }
        p.setStatus(StatusParteConta.A);
        p.setIdPdvVendaCabecalho(idCupom);
        parteRepository.save(p);
    }

    /** Cupom da parte cancelado no caixa: volta a pendente. */
    @Transactional
    public boolean liberarParteDoCupom(Long idCupom) {
        return parteRepository.findFirstByIdPdvVendaCabecalhoAndStatus(idCupom, StatusParteConta.A).map(p -> {
            p.setStatus(StatusParteConta.P);
            p.setIdPdvVendaCabecalho(null);
            parteRepository.save(p);
            return true;
        }).orElse(false);
    }

    /**
     * Cupom finalizado. Se era de uma parte por itens, fatura a parte (e fecha a conta se não sobrou nada); devolve
     * {@code true} quando tratou como parte (o chamador não aplica o fechamento total).
     */
    @Transactional
    public boolean faturarParteDoCupom(Long idCupom, PdvOperador operador) {
        var opt = parteRepository.findFirstByIdPdvVendaCabecalhoAndStatus(idCupom, StatusParteConta.A);
        if (opt.isEmpty()) return false;
        ContaAbertaParte p = opt.get();
        p.setStatus(StatusParteConta.F);
        parteRepository.save(p);
        ContaAberta conta = contaRepository.buscarComItens(p.getContaAberta().getId()).orElseThrow();
        boolean restaItemLivre = conta.getItens().stream().anyMatch(ContaAbertaItem::estaAtivoELivre);
        boolean restaParte = parteRepository.listarAtivas(conta.getId()).stream()
                .anyMatch(x -> x.getStatus() != StatusParteConta.F);
        if (!restaItemLivre && !restaParte) contaService.fecharPorPartes(conta, idCupom, operador);
        return true;
    }

    /** Conta fechada num cupom só: as partes E/V recebidas passam a faturadas, ligadas ao cupom. */
    @Transactional
    public void faturarPartesParciais(Long idConta, Long idCupom) {
        for (ContaAbertaParte p : parteRepository.listarAtivas(idConta)) {
            if (!p.ehPorItens() && p.getStatus() == StatusParteConta.Q) {
                p.setStatus(StatusParteConta.F);
                p.setIdPdvVendaCabecalho(idCupom);
                parteRepository.save(p);
            }
        }
    }

    // ------------------------------------------------------------------ internos

    private ContaAberta carregarAberta(Long idConta) {
        ContaAberta conta = contaRepository.buscarComItens(idConta)
                .orElseThrow(() -> new IllegalArgumentException("Conta não encontrada."));
        if (conta.getStatus() != StatusContaAberta.A) {
            throw new IllegalStateException("A conta não está aberta (status " + conta.getStatus() + ").");
        }
        return conta;
    }

    private void exigirSemParcialAtivo(ContaAberta conta, String msg) {
        if (parteRepository.listarAtivas(conta.getId()).stream().anyMatch(p -> !p.ehPorItens())) {
            throw new IllegalStateException(msg);
        }
    }

    private BigDecimal itensLivres(ContaAberta conta) {
        return conta.getItens().stream().filter(ContaAbertaItem::estaAtivoELivre)
                .map(ContaAbertaItem::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private ContaAbertaParte novaParte(ContaAberta conta, ModoDivisaoConta modo, String rotulo, PdvOperador op) {
        ContaAbertaParte p = new ContaAbertaParte();
        p.setContaAberta(conta);
        p.setNumero(parteRepository.maiorNumero(conta.getId()) + 1);
        p.setModo(modo);
        p.setStatus(StatusParteConta.P);
        p.setRotulo(rotulo != null && !rotulo.isBlank() ? rotulo.trim() : "Parte");
        p.setIdOperador(op != null ? op.getId() : null);
        p.setDataHora(LocalDateTime.now());
        return p;
    }
}
