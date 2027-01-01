package br.com.cactusdigital.erp.estoque.service;

import java.util.stream.Collectors;
import java.util.Set;
import java.util.List;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaRecebimentoRequest;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaDadosFiscaisResponse;
import br.com.cactusdigital.erp.estoque.dto.DepositoResponse;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaEstoqueRequest;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaEstoqueResponse;
import br.com.cactusdigital.erp.estoque.dto.TransferenciaDocumentoRequest;
import br.com.cactusdigital.erp.estoque.dto.SaldoDisponivelResponse;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.OrigemReserva;
import br.com.cactusdigital.erp.estoque.dto.ReservaRequest;
import br.com.cactusdigital.erp.estoque.entity.SituacaoTransferencia;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.TransferenciaEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.TransferenciaEstoqueRepository;
import br.com.cactusdigital.erp.estoque.entity.Lote;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoqueLote;
import br.com.cactusdigital.erp.estoque.repository.LoteRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueLoteRepository;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Fluxo: SOLICITADA → APROVADA → SEPARADA → EM_TRANSITO → CONCLUIDA. A origem (ou o destino) solicita; a origem
 * aprova, separa e envia; o destino confere e recebe.
 * {@code enviar()} registra {@code TRANSFERENCIA_SAIDA} no depósito origem (via
 * {@link EstoqueMovimentoService}, mesmo ledger de qualquer outro movimento);
 * {@code receber()} registra {@code TRANSFERENCIA_ENTRADA} no destino. A quantidade "em
 * trânsito" entre os dois passos mora só nesta entidade — sem depósito virtual fake.
 */
@Service
@RequiredArgsConstructor
public class TransferenciaEstoqueService {

    private final TransferenciaEstoqueRepository repository;
    private final DepositoService depositoService;
    private final EstoqueMovimentoService movimentoService;
    private final SaldoEstoqueService saldoEstoqueService;
    private final EstoqueMapper mapper;
    private final EmpresasDoUsuario empresasDoUsuario;
    private final ReservaEstoqueService reservaService;
    private final ControleProdutoService controleProdutoService;
    private final PlatformTransactionManager gerenciadorTransacao;
    private final LoteRepository loteRepository;
    private final SaldoEstoqueLoteRepository saldoLoteRepository;
    private final br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository saldoRepository;

    /** Sem depósito: tudo que sai ou chega na empresa ativa (é como a filial de destino vê o que vai receber). */
    @Transactional(readOnly = true)
    public Page<TransferenciaEstoqueResponse> listar(Long depositoId, Pageable pageable) {
        if (depositoId == null) {
            Long empresaId = EscopoEmpresa.restrita();
            return (empresaId == null ? repository.findAll(pageable)
                    : repository.findByDepositoOrigemEmpresaIdOrDepositoDestinoEmpresaId(empresaId, empresaId, pageable))
                    .map(mapper::toResponse);
        }
        if (EscopoEmpresa.restrita() != null) {
            EscopoEmpresa.exigir(depositoService.buscarEntidade(depositoId));
        }
        return repository.findByDepositoOrigemIdOrDepositoDestinoId(depositoId, depositoId, pageable).map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public TransferenciaEstoqueResponse buscarPorId(Long id) {
        TransferenciaEstoque transferencia = buscarEntidade(id);
        if (EscopoEmpresa.restrita() != null
                && !EscopoEmpresa.permite(transferencia.getDepositoDestino().getEmpresaId())) {
            EscopoEmpresa.exigir(transferencia.getDepositoOrigem());
        }
        return mapper.toResponse(transferencia);
    }

    /** Sem {@code @Transactional}: acesso à outra filial e produto são consultados em outros serviços. */
    public TransferenciaEstoqueResponse criar(TransferenciaEstoqueRequest request) {
        TransactionTemplate transacao = new TransactionTemplate(gerenciadorTransacao);
        exigirPontas(transacao, request.depositoOrigemId(), request.depositoDestinoId());
        controleProdutoService.exigirAtivos(List.of(request.produtoId()));
        return transacao.execute(s -> mapper.toResponse(gravar(request)));
    }

    /** Vários itens num documento só: grava todos ou nenhum. */
    public List<TransferenciaEstoqueResponse> criarDocumento(TransferenciaDocumentoRequest request) {
        TransactionTemplate transacao = new TransactionTemplate(gerenciadorTransacao);
        exigirPontas(transacao, request.depositoOrigemId(), request.depositoDestinoId());
        if (request.itens().stream().map(i -> i.produtoId() + ":" + i.loteId()).distinct().count() < request.itens().size()) {
            throw new BusinessException(EstoqueErrorCode.TRANSFERENCIA_ITEM_REPETIDO);
        }
        controleProdutoService.exigirAtivos(request.itens().stream().map(TransferenciaDocumentoRequest.Item::produtoId).toList());
        return transacao.execute(s -> {
            List<TransferenciaEstoque> linhas = request.itens().stream()
                    .map(i -> gravar(new TransferenciaEstoqueRequest(i.produtoId(), request.depositoOrigemId(),
                            request.depositoDestinoId(), i.loteId(), i.quantidade(), request.observacao())))
                    .toList();
            if (linhas.size() > 1) {
                linhas.forEach(l -> l.setDocumentoId(linhas.getFirst().getId()));
            }
            return linhas.stream().map(mapper::toResponse).toList();
        });
    }

    public enum AcaoDocumento {
        APROVAR, SEPARAR, ENVIAR, RECEBER, CANCELAR
    }

    /**
     * Aplica a ação a todas as linhas do documento que estão na situação esperada, numa transação: se uma falhar
     * (saldo, por exemplo), nenhuma muda. RECEBER recebe a quantidade enviada; divergência é conferida por item.
     */
    @Transactional
    public List<TransferenciaEstoqueResponse> avancarDocumento(Long documentoId, AcaoDocumento acao, Long usuarioId) {
        Set<SituacaoTransferencia> aceitas = switch (acao) {
            case APROVAR -> Set.of(SituacaoTransferencia.SOLICITADA);
            case SEPARAR -> Set.of(SituacaoTransferencia.APROVADA);
            case ENVIAR -> Set.of(SituacaoTransferencia.SEPARADA);
            case RECEBER -> Set.of(SituacaoTransferencia.EM_TRANSITO);
            case CANCELAR -> Set.of(SituacaoTransferencia.SOLICITADA, SituacaoTransferencia.APROVADA,
                    SituacaoTransferencia.SEPARADA);
        };
        // ordem fixa por produto: duas operações simultâneas travam os saldos na mesma sequência
        List<Long> ids = repository.findByDocumentoIdOrderById(documentoId).stream()
                .filter(t -> aceitas.contains(t.getSituacao()))
                .sorted(java.util.Comparator.comparing(TransferenciaEstoque::getProdutoId))
                .map(TransferenciaEstoque::getId)
                .toList();
        if (ids.isEmpty()) {
            throw new ConflictException(EstoqueErrorCode.TRANSFERENCIA_SITUACAO_INVALIDA);
        }
        return ids.stream().map(id -> switch (acao) {
            case APROVAR -> aprovar(id, usuarioId);
            case SEPARAR -> separar(id, usuarioId);
            case ENVIAR -> enviar(id, usuarioId);
            case RECEBER -> receber(id, null, usuarioId);
            case CANCELAR -> cancelar(id);
        }).toList();
    }

    /** Disponível para transferir (físico menos reservado e bloqueado), também na origem de outra filial acessível. */
    public SaldoDisponivelResponse disponivel(Long produtoId, Long depositoId) {
        TransactionTemplate transacao = new TransactionTemplate(gerenciadorTransacao);
        exigirFilialAcessivel(transacao.execute(s -> depositoService.buscarEntidade(depositoId)));
        return new SaldoDisponivelResponse(produtoId, depositoId, transacao.execute(s -> saldoRepository
                .findByProdutoIdAndDepositoId(produtoId, depositoId)
                .map(saldo -> saldo.getQuantidadeDisponivel().max(BigDecimal.ZERO))
                .orElse(BigDecimal.ZERO)));
    }

    private void exigirPontas(TransactionTemplate transacao, Long origemId, Long destinoId) {
        if (origemId.equals(destinoId)) {
            throw new BusinessException(EstoqueErrorCode.TRANSFERENCIA_DEPOSITO_IGUAL);
        }
        // Uma das pontas é da empresa ativa; a outra precisa ser uma filial a que o usuário tem acesso.
        Deposito outra = transacao.execute(s -> {
            Deposito origem = depositoService.buscarEntidade(origemId);
            Deposito destino = depositoService.buscarEntidade(destinoId);
            if (EscopoEmpresa.permite(origem.getEmpresaId())) {
                return destino;
            }
            EscopoEmpresa.exigir(destino);
            return origem;
        });
        exigirFilialAcessivel(outra);
    }

    private TransferenciaEstoque gravar(TransferenciaEstoqueRequest request) {
        Deposito origem = depositoService.buscarEntidade(request.depositoOrigemId());
        Deposito destino = depositoService.buscarEntidade(request.depositoDestinoId());
        Lote lote = null;
        if (request.loteId() != null) {
            lote = loteRepository.findById(request.loteId())
                    .filter(l -> l.getProdutoId().equals(request.produtoId()))
                    .orElseThrow(() -> NotFoundException.of("Lote", request.loteId()));
            BigDecimal noLote = saldoLoteRepository
                    .findByProdutoIdAndDepositoIdAndLoteId(request.produtoId(), origem.getId(), lote.getId())
                    .map(SaldoEstoqueLote::getQuantidade).orElse(BigDecimal.ZERO);
            if (request.quantidade().compareTo(noLote) > 0) {
                throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, controleProdutoService.nome(request.produtoId())
                        + ": saldo insuficiente no lote " + lote.getCodigo() + ": disponível " + noLote.stripTrailingZeros().toPlainString());
            }
        }
        TransferenciaEstoque transferencia = TransferenciaEstoque.builder()
                .lote(lote)
                .produtoId(request.produtoId())
                .depositoOrigem(origem)
                .depositoDestino(destino)
                .quantidade(request.quantidade())
                .situacao(SituacaoTransferencia.SOLICITADA)
                .observacao(request.observacao())
                .build();
        return repository.save(transferencia);
    }

    public List<DepositoResponse> depositosDisponiveis() {
        Set<Long> empresas = empresasDoUsuario.listar().stream()
                .filter(a -> a.pode("ESTOQUE_CONSULTAR"))
                .map(EmpresasDoUsuario.Acesso::empresaId)
                .collect(Collectors.toSet());
        return depositoService.listarAtivosDasEmpresas(empresas);
    }

    @Transactional
    public TransferenciaEstoqueResponse aprovar(Long id, Long usuarioId) {
        TransferenciaEstoque transferencia = buscarEntidadeParaAtualizar(id);
        EscopoEmpresa.exigir(transferencia.getDepositoOrigem());
        exigirSituacao(transferencia, SituacaoTransferencia.SOLICITADA);
        transferencia.setSituacao(SituacaoTransferencia.APROVADA);
        transferencia.setUsuarioAprovacaoId(usuarioId);
        transferencia.setDataAprovacao(Instant.now());
        return mapper.toResponse(transferencia);
    }

    /** Separar reserva o saldo na origem: a venda não leva a mercadoria já separada; o envio consome a reserva. */
    @Transactional
    public TransferenciaEstoqueResponse separar(Long id, Long usuarioId) {
        TransferenciaEstoque transferencia = buscarEntidadeParaAtualizar(id);
        EscopoEmpresa.exigir(transferencia.getDepositoOrigem());
        exigirSituacao(transferencia, SituacaoTransferencia.APROVADA);
        transferencia.setSituacao(SituacaoTransferencia.SEPARADA);
        transferencia.setUsuarioSeparacaoId(usuarioId);
        transferencia.setDataSeparacao(Instant.now());
        reservaService.reservar(OrigemReserva.TRANSFERENCIA, id, new ReservaRequest(List.of(new ReservaRequest.Item(
                transferencia.getProdutoId(), transferencia.getDepositoOrigem().getId(), transferencia.getQuantidade())),
                null, false));
        return mapper.toResponse(transferencia);
    }

    @Transactional(readOnly = true)
    public TransferenciaDadosFiscaisResponse dadosFiscais(Long id) {
        TransferenciaEstoque t = buscarEntidade(id);
        EscopoEmpresa.exigir(t.getDepositoOrigem());
        Long origem = t.getDepositoOrigem().getEmpresaId();
        Long destino = t.getDepositoDestino().getEmpresaId();
        BigDecimal total = t.getCustoUnitario() == null ? null : t.getCustoUnitario().multiply(t.getQuantidade());
        return new TransferenciaDadosFiscaisResponse(t.getId(), !origem.equals(destino), origem, destino, "5152", "6152",
                t.getProdutoId(), t.getLote() != null ? t.getLote().getId() : null, t.getQuantidade(),
                t.getCustoUnitario(), total, t.getSituacao(), t.getDataEnvio());
    }

    @Transactional
    public TransferenciaEstoqueResponse enviar(Long id, Long usuarioId) {
        TransferenciaEstoque transferencia = buscarEntidadeParaAtualizar(id);
        EscopoEmpresa.exigir(transferencia.getDepositoOrigem());
        exigirSituacao(transferencia, SituacaoTransferencia.SEPARADA);

        // Captura o custo médio ponderado da origem ANTES do envio — receber() pode
        // acontecer dias depois, quando não dá mais pra reconsultar "quanto valia" na
        // origem (o saldo lá já pode ter mudado de custo com novas entradas).
        BigDecimal custoNaOrigem = saldoEstoqueService.buscarPorProdutoEDeposito(
                transferencia.getProdutoId(), transferencia.getDepositoOrigem().getId()).custoMedioPonderado();

        movimentoService.registrar(new EstoqueMovimentoRequest(
                transferencia.getProdutoId(), transferencia.getDepositoOrigem().getId(),
                transferencia.getLote() != null ? transferencia.getLote().getId() : null, null,
                TipoMovimentoEstoque.TRANSFERENCIA_SAIDA, null, transferencia.getQuantidade(), null,
                OrigemMovimentoEstoque.TRANSFERENCIA, transferencia.getId(), null,
                "Transferência #" + transferencia.getId() + " — envio",
                OrigemReserva.TRANSFERENCIA, transferencia.getId()), usuarioId);

        transferencia.setCustoUnitario(custoNaOrigem);
        transferencia.setSituacao(SituacaoTransferencia.EM_TRANSITO);
        transferencia.setUsuarioEnvioId(usuarioId);
        transferencia.setDataEnvio(Instant.now());
        return mapper.toResponse(transferencia);
    }

    @Transactional
    public TransferenciaEstoqueResponse receber(Long id, TransferenciaRecebimentoRequest conferencia, Long usuarioId) {
        TransferenciaEstoque transferencia = buscarEntidadeParaAtualizar(id);
        EscopoEmpresa.exigir(transferencia.getDepositoDestino());
        exigirSituacao(transferencia, SituacaoTransferencia.EM_TRANSITO);

        BigDecimal recebida = conferencia == null ? transferencia.getQuantidade() : conferencia.quantidadeRecebida();
        int comparacao = recebida.compareTo(transferencia.getQuantidade());
        if (comparacao > 0) {
            throw new BusinessException(EstoqueErrorCode.TRANSFERENCIA_RECEBIDA_A_MAIOR);
        }
        if (comparacao < 0) {
            if (conferencia.motivoDivergencia() == null || conferencia.motivoDivergencia().isBlank()) {
                throw new BusinessException(EstoqueErrorCode.TRANSFERENCIA_DIVERGENCIA_SEM_MOTIVO);
            }
            transferencia.setMotivoDivergencia(conferencia.motivoDivergencia().strip());
        }
        transferencia.setQuantidadeRecebida(recebida);

        // A falta não volta para a origem: a saída já aconteceu e a diferença fica registrada aqui.
        if (recebida.signum() > 0) movimentoService.registrar(new EstoqueMovimentoRequest(
                transferencia.getProdutoId(), transferencia.getDepositoDestino().getId(),
                transferencia.getLote() != null ? transferencia.getLote().getId() : null, null,
                TipoMovimentoEstoque.TRANSFERENCIA_ENTRADA, null, recebida, transferencia.getCustoUnitario(),
                OrigemMovimentoEstoque.TRANSFERENCIA, transferencia.getId(), null,
                "Transferência #" + transferencia.getId() + " — recebimento"), usuarioId);

        transferencia.setSituacao(SituacaoTransferencia.CONCLUIDA);
        transferencia.setUsuarioRecebimentoId(usuarioId);
        transferencia.setDataRecebimento(Instant.now());
        return mapper.toResponse(transferencia);
    }

    @Transactional
    public TransferenciaEstoqueResponse cancelar(Long id) {
        TransferenciaEstoque transferencia = buscarEntidadeParaAtualizar(id);
        EscopoEmpresa.exigir(transferencia.getDepositoOrigem());
        if (!Set.of(SituacaoTransferencia.SOLICITADA, SituacaoTransferencia.APROVADA, SituacaoTransferencia.SEPARADA)
                .contains(transferencia.getSituacao())) {
            throw new ConflictException(EstoqueErrorCode.TRANSFERENCIA_SITUACAO_INVALIDA);
        }
        transferencia.setSituacao(SituacaoTransferencia.CANCELADA);
        reservaService.liberar(OrigemReserva.TRANSFERENCIA, id);
        return mapper.toResponse(transferencia);
    }

    /** A outra ponta pode ser de outra empresa, desde que o usuário tenha acesso ao estoque dela (mesma regra do EST-18). */
    private void exigirFilialAcessivel(Deposito destino) {
        if (EscopoEmpresa.permite(destino.getEmpresaId())) {
            return;
        }
        if (empresasDoUsuario.listar().stream()
                .noneMatch(a -> a.empresaId().equals(destino.getEmpresaId()) && a.pode("ESTOQUE_CONSULTAR"))) {
            throw new AccessDeniedException("Sem acesso à outra filial");
        }
    }

    private void exigirSituacao(TransferenciaEstoque transferencia, SituacaoTransferencia esperada) {
        if (transferencia.getSituacao() != esperada) {
            throw new ConflictException(EstoqueErrorCode.TRANSFERENCIA_SITUACAO_INVALIDA);
        }
    }

    private TransferenciaEstoque buscarEntidadeParaAtualizar(Long id) {
        return repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Transferência de estoque", id));
    }

    private TransferenciaEstoque buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Transferência de estoque", id));
    }
}
