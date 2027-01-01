package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.estoque.dto.ReservaRequest;
import br.com.cactusdigital.erp.estoque.dto.ReservaResponse;
import br.com.cactusdigital.erp.estoque.entity.OrigemReserva;
import br.com.cactusdigital.erp.estoque.entity.ReservaEstoque;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SituacaoReserva;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.ReservaEstoqueRepository;
import br.com.cactusdigital.erp.estoque.repository.ReservaEstoqueRepository.Chave;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reservas de saldo. Ordem de travamento sempre saldo → reserva (a mesma do lançamento de movimento), percorrendo os
 * saldos por depósito/produto.
 */
@Service
@RequiredArgsConstructor
public class ReservaEstoqueService {

    private static final Comparator<Chave> ORDEM = Comparator.comparing(Chave::depositoId).thenComparing(Chave::produtoId);

    private final ReservaEstoqueRepository repository;
    private final SaldoEstoqueRepository saldoRepository;
    private final br.com.cactusdigital.erp.estoque.repository.DepositoRepository depositoRepository;
    private final ControleProdutoService controleProdutoService;

    @Transactional(readOnly = true)
    public Page<ReservaResponse> listar(Long produtoId, Long depositoId, OrigemReserva tipo, Long origemId,
            boolean soAtivas, Pageable pageable) {
        return repository.buscar(produtoId, depositoId, tipo, origemId, soAtivas, EscopoEmpresa.restrita(), pageable).map(this::resposta);
    }

    /** Idempotente: repetir o mesmo pedido deixa o mesmo estado. */
    @Transactional
    public List<ReservaResponse> reservar(OrigemReserva tipo, Long origemId, ReservaRequest request) {
        Map<Chave, BigDecimal> desejado = new TreeMap<>(ORDEM);
        request.itens().forEach(i -> desejado.merge(new Chave(i.produtoId(), i.depositoId()), i.quantidade(), BigDecimal::add));
        repository.chavesDaOrigem(tipo, origemId).forEach(c -> desejado.putIfAbsent(c, BigDecimal.ZERO));
        if (EscopoEmpresa.restrita() != null) {
            desejado.keySet().forEach(c -> EscopoEmpresa.exigir(depositoRepository.findById(c.depositoId())
                    .orElseThrow(() -> NotFoundException.of("Depósito", c.depositoId()))));
        }
        return desejado.entrySet().stream()
                .map(e -> ajustar(tipo, origemId, e.getKey(), e.getValue(), request.expiraEm(), request.parcial()))
                .filter(r -> r != null && r.getSituacao() == SituacaoReserva.ATIVA)
                .map(this::resposta)
                .toList();
    }

    /** Solta tudo o que a origem ainda segura. Idempotente. */
    @Transactional
    public void liberar(OrigemReserva tipo, Long origemId) {
        reservar(tipo, origemId, new ReservaRequest(List.of(), null, false));
    }

    /** Saída da própria origem: baixa a reserva antes de conferir o disponível. {@code saldo} já vem travado. */
    void consumir(SaldoEstoque saldo, OrigemReserva tipo, Long origemId, BigDecimal quantidade) {
        repository.travar(tipo, origemId, saldo.getProdutoId(), saldo.getDeposito().getId()).ifPresent(reserva -> {
            BigDecimal baixa = reserva.getQuantidadePendente().min(quantidade);
            if (baixa.signum() > 0) {
                reserva.setQuantidadeConsumida(reserva.getQuantidadeConsumida().add(baixa));
                if (reserva.getQuantidadeConsumida().compareTo(reserva.getQuantidade()) >= 0) {
                    reserva.setSituacao(SituacaoReserva.CONSUMIDA);
                }
                saldo.setQuantidadeReservada(saldo.getQuantidadeReservada().subtract(baixa));
            }
        });
    }

    /** Estorno de uma saída da origem: devolve à reserva o que tinha sido consumido (se ela não foi liberada). */
    void restaurar(SaldoEstoque saldo, OrigemReserva tipo, Long origemId, BigDecimal quantidade) {
        repository.travar(tipo, origemId, saldo.getProdutoId(), saldo.getDeposito().getId())
                .filter(r -> r.getSituacao() == SituacaoReserva.ATIVA || r.getSituacao() == SituacaoReserva.CONSUMIDA)
                .ifPresent(reserva -> {
                    BigDecimal volta = reserva.getQuantidadeConsumida().min(quantidade);
                    reserva.setQuantidadeConsumida(reserva.getQuantidadeConsumida().subtract(volta));
                    reserva.setSituacao(SituacaoReserva.ATIVA);
                    saldo.setQuantidadeReservada(saldo.getQuantidadeReservada().add(volta));
                });
    }

    @Scheduled(fixedDelayString = "${cactus.estoque.reserva.expiracao-ms:300000}",
            initialDelayString = "${cactus.estoque.reserva.expiracao-ms:300000}")
    @TarefaUnica("reserva-estoque-expiracao")
    @Transactional
    public void expirar() {
        Instant agora = Instant.now();
        repository.chavesExpiradas(agora).stream().sorted(ORDEM).forEach(chave ->
                saldoRepository.buscarParaAtualizar(chave.produtoId(), chave.depositoId()).ifPresent(saldo ->
                        repository.travarExpiradas(chave.produtoId(), chave.depositoId(), agora).forEach(reserva -> {
                            saldo.setQuantidadeReservada(
                                    saldo.getQuantidadeReservada().subtract(reserva.getQuantidadePendente()));
                            reserva.setSituacao(SituacaoReserva.EXPIRADA);
                        })));
    }

    private ReservaEstoque ajustar(OrigemReserva tipo, Long origemId, Chave chave, BigDecimal quantidade, Instant expiraEm,
            boolean parcial) {
        SaldoEstoque saldo = saldoRepository.buscarParaAtualizar(chave.produtoId(), chave.depositoId()).orElse(null);
        ReservaEstoque reserva = repository.travar(tipo, origemId, chave.produtoId(), chave.depositoId()).orElse(null);
        BigDecimal anterior = reserva != null ? reserva.getQuantidadePendente() : BigDecimal.ZERO;
        BigDecimal livre = saldo != null
                ? saldo.getQuantidadeDisponivel().add(anterior).max(BigDecimal.ZERO)
                : BigDecimal.ZERO;
        if (quantidade.compareTo(livre) > 0 && !parcial) {
            throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, controleProdutoService.nome(chave.produtoId())
                    + ": disponível para reserva " + livre.stripTrailingZeros().toPlainString());
        }
        BigDecimal nova = quantidade.min(livre);
        if (saldo == null || nova.signum() == 0) {
            if (reserva != null) {
                reserva.setSituacao(SituacaoReserva.LIBERADA);
                if (saldo != null) {
                    saldo.setQuantidadeReservada(saldo.getQuantidadeReservada().subtract(anterior));
                }
            }
            return reserva;
        }
        if (reserva == null) {
            reserva = new ReservaEstoque();
            reserva.setOrigemTipo(tipo);
            reserva.setOrigemId(origemId);
            reserva.setProdutoId(chave.produtoId());
            reserva.setDepositoId(chave.depositoId());
        }
        reserva.setQuantidade(nova);
        reserva.setQuantidadeConsumida(BigDecimal.ZERO);
        reserva.setSituacao(SituacaoReserva.ATIVA);
        reserva.setExpiraEm(expiraEm);
        saldo.setQuantidadeReservada(saldo.getQuantidadeReservada().subtract(anterior).add(nova));
        return repository.save(reserva);
    }

    private ReservaResponse resposta(ReservaEstoque r) {
        return new ReservaResponse(r.getId(), r.getOrigemTipo(), r.getOrigemId(), r.getProdutoId(), r.getDepositoId(),
                r.getQuantidade(), r.getQuantidadeConsumida(), r.getQuantidadePendente(), r.getSituacao(), r.getExpiraEm());
    }
}
