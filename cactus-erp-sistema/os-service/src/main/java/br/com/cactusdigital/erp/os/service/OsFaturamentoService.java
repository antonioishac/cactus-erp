package br.com.cactusdigital.erp.os.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.os.client.EstoqueClient;
import br.com.cactusdigital.erp.os.client.FinanceiroClient;
import br.com.cactusdigital.erp.os.dto.EncerrarOsRequest;
import br.com.cactusdigital.erp.os.dto.OsAberturaResponse;
import br.com.cactusdigital.erp.os.entity.OsAbertura;
import br.com.cactusdigital.erp.os.entity.OsBaixaEstoque;
import br.com.cactusdigital.erp.os.entity.OsEvolucao;
import br.com.cactusdigital.erp.os.entity.TipoItemOs;
import br.com.cactusdigital.erp.os.exception.OsErrorCode;
import br.com.cactusdigital.erp.os.mapper.OsMapper;
import br.com.cactusdigital.erp.os.repository.OsAberturaRepository;
import br.com.cactusdigital.erp.os.repository.OsBaixaEstoqueRepository;
import br.com.cactusdigital.erp.os.repository.OsEvolucaoRepository;
import br.com.cactusdigital.erp.os.repository.OsStatusRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Encerramento e reabertura da OS e seus efeitos nos outros serviços. As chamadas remotas ficam fora de transação:
 * uma transação curta marca a OS ({@code operacaoIniciadaEm}), outra conclui.
 * <p>
 * Encerrar: se falhar, o título é cancelado e as peças voltam (só as que de fato saíram). O que não der para desfazer
 * na hora fica marcado e é desfeito pelo próximo encerramento ou reabertura. Cada tentativa grava linhas novas de
 * baixa, antes de chamar o estoque. Reabrir não precisa de compensação: cancelar o título (primeiro, é o único passo
 * que pode ser recusado) e devolver as peças são idempotentes, basta repetir.
 */
@Service
@RequiredArgsConstructor
public class OsFaturamentoService {

    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final OsAberturaRepository repository;
    private final OsBaixaEstoqueRepository baixaRepository;
    private final OsEvolucaoRepository evolucaoRepository;
    private final OsStatusRepository statusRepository;
    private final EstoqueClient estoqueClient;
    private final FinanceiroClient financeiroClient;
    private final OsMapper mapper;
    private final TransactionTemplate transacao;

    private record Peca(Long produtoId, BigDecimal quantidade) {
    }

    private record Fechamento(Instant marca, boolean interrompido, Long empresaId, Long clienteId, BigDecimal valorTotal,
            List<Peca> pecas, boolean cobrar, int parcelas) {
    }

    private record Reabertura(Instant marca, boolean encerrada, boolean faturada) {
    }

    public OsAberturaResponse encerrar(Long id, EncerrarOsRequest request) {
        Fechamento f = transacao.execute(status -> iniciarEncerramento(id, request));
        boolean tituloPendente = f.interrompido();
        try {
            if (f.interrompido()) {
                desfazerInterrompido(id, true);
                tituloPendente = false;
            }
            List<OsBaixaEstoque> baixas = List.of();
            if (!f.pecas().isEmpty()) {
                exigirDepositoDaEmpresa(f.empresaId(), request.depositoId());
                baixas = transacao.execute(status -> baixaRepository.saveAll(f.pecas().stream()
                        .<OsBaixaEstoque>map(p -> OsBaixaEstoque.builder()
                                .osAberturaId(id)
                                .produtoId(p.produtoId())
                                .depositoId(request.depositoId())
                                .quantidade(p.quantidade())
                                .build())
                        .toList()));
            }
            baixas.forEach(b -> estoqueClient.baixar(
                    b.getProdutoId(), b.getDepositoId(), b.getQuantidade(), b.getId(), id));
            if (f.cobrar()) {
                tituloPendente = true; // mesmo sem resposta o título pode ter sido criado
                gerarTitulos(id, f, request);
            }
            return transacao.execute(status -> {
                OsAbertura os = daMarca(id, f.marca());
                os.setFaturada(f.cobrar());
                os.setDataFim(LocalDate.now());
                finalizar(os);
                os.setOperacaoIniciadaEm(null);
                return mapper.toResponse(os);
            });
        } catch (RuntimeException falha) {
            if (donaDaMarca(id, f.marca())) {
                Instant pendencia = null;
                try {
                    desfazerInterrompido(id, tituloPendente);
                } catch (RuntimeException aoDesfazer) {
                    falha.addSuppressed(aoDesfazer);
                    pendencia = Instant.EPOCH;
                }
                liberar(id, f.marca(), pendencia, falha);
            }
            throw falha;
        }
    }

    public OsAberturaResponse reabrir(Long id, String motivo) {
        Reabertura r = transacao.execute(status -> iniciarReabertura(id));
        try {
            if (!r.encerrada()) {
                desfazerInterrompido(id, true);
            } else {
                if (r.faturada()) {
                    financeiroClient.cancelar(id);
                    transacao.executeWithoutResult(status -> daMarca(id, r.marca()).setFaturada(false));
                }
                devolver(id, false);
            }
            return transacao.execute(status -> {
                OsAbertura os = daMarca(id, r.marca());
                baixaRepository.deleteAll(baixaRepository.findByOsAberturaId(id));
                os.setFaturada(false);
                os.setDataFim(null);
                voltarStatus(os);
                os.setOperacaoIniciadaEm(null);
                os.getEvolucoes().add(evolucaoRepository.save(OsEvolucao.builder()
                        .osAbertura(os)
                        .dataRegistro(LocalDate.now())
                        .horaRegistro(LocalTime.now().format(FORMATO_HORA))
                        .observacao("OS reaberta: " + motivo.trim())
                        .enviarEmail(false)
                        .build()));
                return mapper.toResponse(os);
            });
        } catch (RuntimeException falha) {
            liberar(id, r.marca(), r.encerrada() ? null : Instant.EPOCH, falha);
            throw falha;
        }
    }

    /** Sem status final no catálogo, ou já num deles, o status fica como está. */
    private void finalizar(OsAbertura os) {
        if (os.getOsStatus().isFinaliza()) {
            return;
        }
        statusRepository.findFirstByFinalizaAndSituacaoOrderById(true, Situacao.ATIVO).ifPresent(destino -> {
            os.setStatusAnteriorId(os.getOsStatus().getId());
            os.setOsStatus(destino);
        });
    }

    private void voltarStatus(OsAbertura os) {
        if (os.getOsStatus().isFinaliza()) {
            Optional.ofNullable(os.getStatusAnteriorId()).flatMap(statusRepository::findById)
                    .or(() -> statusRepository.findFirstByFinalizaAndSituacaoOrderById(false, Situacao.ATIVO))
                    .ifPresent(os::setOsStatus);
        }
        os.setStatusAnteriorId(null);
    }

    private Fechamento iniciarEncerramento(Long id, EncerrarOsRequest request) {
        OsAbertura os = bloquear(id);
        if (os.getDataFim() != null) {
            throw new ConflictException(OsErrorCode.ENCERRADA);
        }
        exigirLivre(os);
        List<Peca> pecas = os.getItens().stream().filter(i -> i.getTipo() == TipoItemOs.PRODUTO)
                .map(i -> new Peca(i.getProdutoId(), i.getQuantidade())).toList();
        boolean cobrar = !Boolean.FALSE.equals(request.faturar()) && os.getValorTotal().signum() > 0;
        int parcelas = request.parcelas() != null ? request.parcelas() : 1;
        if (cobrar && os.getValorTotal().compareTo(BigDecimal.valueOf(parcelas, 2)) < 0) {
            throw new BusinessException(OsErrorCode.VALOR_MENOR_QUE_PARCELAS);
        }
        if (!pecas.isEmpty() && request.depositoId() == null) {
            throw new BusinessException(OsErrorCode.DEPOSITO_OBRIGATORIO);
        }
        boolean interrompido = os.getOperacaoIniciadaEm() != null;
        return new Fechamento(marcar(os), interrompido, os.getEmpresaId(), os.getClienteId(), os.getValorTotal(),
                pecas, cobrar, parcelas);
    }

    private Reabertura iniciarReabertura(Long id) {
        OsAbertura os = bloquear(id);
        exigirLivre(os);
        boolean encerrada = os.getDataFim() != null;
        if (!encerrada && os.getOperacaoIniciadaEm() == null) {
            throw new ConflictException(OsErrorCode.NAO_ENCERRADA);
        }
        return new Reabertura(marcar(os), encerrada, os.isFaturada());
    }

    /** OS que não chegou a encerrar: cancela o título e devolve o que saiu. Pode repetir. */
    private void desfazerInterrompido(Long id, boolean cancelarTitulo) {
        if (cancelarTitulo) {
            financeiroClient.cancelar(id);
        }
        List<OsBaixaEstoque> baixas = devolver(id, true);
        transacao.executeWithoutResult(status -> baixaRepository.deleteAll(baixas));
    }

    private List<OsBaixaEstoque> devolver(Long osId, boolean somenteSeBaixada) {
        List<OsBaixaEstoque> baixas = baixaRepository.findByOsAberturaId(osId);
        baixas.forEach(b -> estoqueClient.devolver(
                b.getProdutoId(), b.getDepositoId(), b.getQuantidade(), b.getId(), osId, somenteSeBaixada));
        return baixas;
    }

    private void gerarTitulos(Long osId, Fechamento f, EncerrarOsRequest request) {
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        LocalDate vencimento = request.primeiroVencimento() != null ? request.primeiroVencimento() : hoje;
        financeiroClient.gerar(new FinanceiroClient.Titulos(osId, f.empresaId(), f.clienteId(), hoje,
                parcelas(f.valorTotal(), vencimento, f.parcelas())));
    }

    private void exigirDepositoDaEmpresa(Long empresaId, Long depositoId) {
        if (!Objects.equals(estoqueClient.empresaDoDeposito(depositoId), empresaId)) {
            throw new BusinessException(OsErrorCode.DEPOSITO_DE_OUTRA_EMPRESA);
        }
    }

    private OsAbertura bloquear(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Ordem de serviço", id));
    }

    private static void exigirLivre(OsAbertura os) {
        if (os.operacaoEmAndamento()) {
            throw new ConflictException(OsErrorCode.OPERACAO_EM_ANDAMENTO);
        }
    }

    private static Instant marcar(OsAbertura os) {
        Instant marca = Instant.now().truncatedTo(ChronoUnit.MICROS);
        os.setOperacaoIniciadaEm(marca);
        return marca;
    }

    private OsAbertura daMarca(Long id, Instant marca) {
        OsAbertura os = bloquear(id);
        if (!marca.equals(os.getOperacaoIniciadaEm())) {
            throw new ConflictException(OsErrorCode.OPERACAO_EM_ANDAMENTO);
        }
        return os;
    }

    private boolean donaDaMarca(Long id, Instant marca) {
        return transacao.execute(status -> marca.equals(bloquear(id).getOperacaoIniciadaEm()));
    }

    private void liberar(Long id, Instant marca, Instant novaMarca, RuntimeException falha) {
        try {
            transacao.executeWithoutResult(status -> {
                OsAbertura os = bloquear(id);
                if (marca.equals(os.getOperacaoIniciadaEm())) {
                    os.setOperacaoIniciadaEm(novaMarca);
                }
            });
        } catch (RuntimeException aoLiberar) {
            falha.addSuppressed(aoLiberar); // a marca expira sozinha
        }
    }

    /** Divide em parcelas iguais (centavos); a última absorve o resto. */
    static List<FinanceiroClient.Parcela> parcelas(BigDecimal total, LocalDate primeiroVencimento, int quantidade) {
        BigDecimal base = total.divide(BigDecimal.valueOf(quantidade), 2, RoundingMode.DOWN);
        List<FinanceiroClient.Parcela> parcelas = new ArrayList<>();
        for (int n = 1; n <= quantidade; n++) {
            BigDecimal valor = n < quantidade ? base : total.subtract(base.multiply(BigDecimal.valueOf(quantidade - 1L)));
            parcelas.add(new FinanceiroClient.Parcela(n, primeiroVencimento.plusMonths(n - 1L), valor));
        }
        return parcelas;
    }
}
