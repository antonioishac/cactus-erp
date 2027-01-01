package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.EstoqueMovimentoRequest;
import br.com.cactusdigital.erp.estoque.dto.InventarioFisicoAbrirRequest;
import br.com.cactusdigital.erp.estoque.dto.InventarioFisicoContagemRequest;
import br.com.cactusdigital.erp.estoque.dto.InventarioFisicoItemResponse;
import br.com.cactusdigital.erp.estoque.dto.InventarioFisicoResponse;
import br.com.cactusdigital.erp.estoque.entity.Deposito;
import br.com.cactusdigital.erp.estoque.entity.DirecaoAjuste;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisico;
import br.com.cactusdigital.erp.estoque.entity.InventarioFisicoItem;
import br.com.cactusdigital.erp.estoque.entity.OrigemMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SaldoEndereco;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SituacaoInventario;
import br.com.cactusdigital.erp.estoque.entity.TipoMovimentoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.InventarioFisicoItemRepository;
import br.com.cactusdigital.erp.estoque.repository.InventarioFisicoRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEnderecoRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import br.com.cactusdigital.erp.estoque.dto.InventarioFisicoItemRequest;
import br.com.cactusdigital.erp.estoque.entity.Lote;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoqueLote;
import br.com.cactusdigital.erp.estoque.repository.EstoqueMovimentoRepository;
import br.com.cactusdigital.erp.estoque.repository.LoteRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueLoteRepository;
import java.util.Comparator;
import java.util.Objects;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@code abrir()} lista uma linha por produto do depósito (por lote, quando há saldo em lote, mais uma "sem lote" com o
 * resto). {@code quantidadeSistema} é refeita na contagem com o saldo <b>no momento em que se contou</b>: o que entrou
 * ou saiu antes disso já está (ou já não está) na prateleira e o que se move depois é preservado, porque o ajuste é a
 * diferença, nunca o saldo absoluto.
 * {@code finalizar()} gera um {@code AJUSTE} (via {@link EstoqueMovimentoService}, mesmo
 * ledger de qualquer outro movimento) pra cada item com divergência ≠ 0.
 */
@Service
@RequiredArgsConstructor
public class InventarioFisicoService {

    private final InventarioFisicoRepository repository;
    private final InventarioFisicoItemRepository itemRepository;
    private final SaldoEstoqueRepository saldoRepository;
    private final DepositoService depositoService;
    private final EstoqueMovimentoService movimentoService;
    private final EstoqueMapper mapper;
    private final SelecaoContagemCiclica selecaoCiclica;
    private final SaldoEnderecoRepository saldoEnderecoRepository;
    private final FechamentoEstoqueService fechamentoService;
    private final SaldoEstoqueLoteRepository saldoLoteRepository;
    private final EstoqueMovimentoRepository movimentoRepository;
    private final LoteRepository loteRepository;

    @Transactional(readOnly = true)
    public Page<InventarioFisicoResponse> listarPorDeposito(Long depositoId, Pageable pageable) {
        if (EscopoEmpresa.restrita() != null) {
            EscopoEmpresa.exigir(depositoService.buscarEntidade(depositoId));
        }
        Page<InventarioFisico> pagina = repository.findByDepositoId(depositoId, pageable);
        if (!pagina.isEmpty()) {
            repository.hidratarItens(pagina.getContent().stream().map(InventarioFisico::getId).toList());
        }
        return pagina.map(mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public InventarioFisicoResponse buscarPorId(Long id) {
        return comOutrosEnderecos(buscarEntidade(id));
    }

    @Transactional
    public InventarioFisicoResponse abrir(InventarioFisicoAbrirRequest request, Long responsavelId) {
        Deposito deposito = depositoService.buscarEntidade(request.depositoId());
        EscopoEmpresa.exigir(deposito);
        EscopoEmpresa.exigir(request.empresaId());

        // lista explícita (contagem sugerida) vale com qualquer saldo: zerado e negativo também se contam
        List<SaldoEstoque> saldos = request.produtoIds() == null || request.produtoIds().isEmpty()
                ? saldoRepository.findAllByDepositoIdAndQuantidadeGreaterThan(request.depositoId(), BigDecimal.ZERO)
                : saldoRepository.findAllByDepositoId(request.depositoId()).stream()
                        .filter(s -> request.produtoIds().contains(s.getProdutoId()))
                        .toList();
        List<SaldoEstoque> selecionados = selecaoCiclica.filtrar(saldos, request);
        if (selecionados.isEmpty() && !saldos.isEmpty()) {
            throw new BusinessException(EstoqueErrorCode.INVENTARIO_SEM_PRODUTOS);
        }

        if (!selecionados.isEmpty()) {
            List<Long> abertos = repository.emAbertoComProdutos(request.depositoId(),
                    selecionados.stream().map(SaldoEstoque::getProdutoId).toList());
            if (!abertos.isEmpty()) {
                throw new ConflictException(EstoqueErrorCode.INVENTARIO_JA_ABERTO, "O inventário #" + abertos.getFirst()
                        + " deste depósito está em aberto com os mesmos produtos; finalize ou cancele antes");
            }
        }

        InventarioFisico inventario = InventarioFisico.builder()
                .empresaId(request.empresaId())
                .deposito(deposito)
                .tipo(request.tipo())
                .situacao(SituacaoInventario.ABERTO)
                .responsavelId(responsavelId)
                .dataAbertura(Instant.now())
                .enderecoIds(request.enderecoIds() == null || request.enderecoIds().isEmpty() ? null
                        : request.enderecoIds().stream().map(String::valueOf).collect(Collectors.joining(",")))
                .build();
        inventario = repository.save(inventario);

        Map<Long, List<SaldoEstoqueLote>> lotes = selecionados.isEmpty() ? Map.of()
                : saldoLoteRepository.comSaldo(request.depositoId(), null).stream()
                        .collect(Collectors.groupingBy(SaldoEstoqueLote::getProdutoId));
        for (SaldoEstoque saldo : selecionados) {
            BigDecimal semLote = saldo.getQuantidade();
            List<SaldoEstoqueLote> doProduto = lotes.getOrDefault(saldo.getProdutoId(), List.of());
            for (SaldoEstoqueLote saldoLote : doProduto) {
                inventario.getItens().add(novoItem(inventario, saldo.getProdutoId(), saldoLote.getLote(), saldoLote.getQuantidade()));
                semLote = semLote.subtract(saldoLote.getQuantidade());
            }
            if (doProduto.isEmpty() || semLote.signum() != 0) {
                inventario.getItens().add(novoItem(inventario, saldo.getProdutoId(), null, semLote));
            }
        }
        repository.flush(); // gera os ids dos itens antes de montar a resposta
        return comOutrosEnderecos(inventario);
    }

    @Transactional
    public InventarioFisicoResponse iniciarContagem(Long id) {
        InventarioFisico inventario = buscarEntidadeParaAtualizar(id);
        exigirSituacao(inventario, SituacaoInventario.ABERTO);
        inventario.setSituacao(SituacaoInventario.EM_CONTAGEM);
        return comOutrosEnderecos(inventario);
    }

    @Transactional
    public void lancarContagem(Long inventarioId, Long itemId, InventarioFisicoContagemRequest request, Long contadorId) {
        InventarioFisico inventario = buscarEmAberto(inventarioId);
        InventarioFisicoItem item = itemRepository.findById(itemId)
                .filter(candidato -> candidato.getInventario().getId().equals(inventarioId))
                .orElseThrow(() -> NotFoundException.of("Item de inventário", itemId));
        Instant agora = Instant.now();
        Instant momento = request.contadoEm() == null || request.contadoEm().isAfter(agora) ? agora : request.contadoEm();
        if (momento.isBefore(inventario.getDataAbertura())) {
            momento = inventario.getDataAbertura();
        }
        item.setQuantidadeSistema(saldoEm(inventario, item.getProdutoId(), item.getLote(), momento));
        item.setQuantidadeContada(request.quantidadeContada());
        item.setContadorId(contadorId);
        item.setDataContagem(momento);
    }

    @Transactional
    public InventarioFisicoResponse incluirItem(Long inventarioId, InventarioFisicoItemRequest request) {
        InventarioFisico inventario = buscarEmAberto(inventarioId);
        List<InventarioFisicoItem> doProduto = inventario.getItens().stream()
                .filter(i -> i.getProdutoId().equals(request.produtoId()))
                .toList();
        if (doProduto.isEmpty()) {
            throw new BusinessException(EstoqueErrorCode.INVENTARIO_SEM_PRODUTOS, "O produto não está neste inventário");
        }
        Lote lote = request.loteId() == null ? null : loteRepository.findById(request.loteId())
                .filter(l -> l.getProdutoId().equals(request.produtoId()))
                .orElseThrow(() -> NotFoundException.of("Lote", request.loteId()));
        if (doProduto.stream().anyMatch(i -> Objects.equals(i.getLote() == null ? null : i.getLote().getId(), request.loteId()))) {
            throw new ConflictException(EstoqueErrorCode.INVENTARIO_ITEM_REPETIDO);
        }
        boolean primeiroLote = lote != null && doProduto.stream().allMatch(i -> i.getLote() == null);
        InventarioFisicoItem novo = novoItem(inventario, request.produtoId(), lote, BigDecimal.ZERO);
        inventario.getItens().add(novo);
        repository.flush();
        novo.setQuantidadeSistema(saldoEm(inventario, request.produtoId(), lote, Instant.now()));
        if (primeiroLote) {
            // a linha que contava o produto inteiro passa a ser só o resto sem lote: precisa ser contada de novo
            for (InventarioFisicoItem total : doProduto) {
                total.setQuantidadeContada(null);
                total.setContadorId(null);
                total.setDataContagem(null);
                total.setQuantidadeSistema(saldoEm(inventario, request.produtoId(), null, Instant.now()));
            }
        }
        repository.flush();
        return comOutrosEnderecos(inventario);
    }

    private static InventarioFisicoItem novoItem(InventarioFisico inventario, Long produtoId, Lote lote, BigDecimal quantidade) {
        return InventarioFisicoItem.builder()
                .inventario(inventario)
                .produtoId(produtoId)
                .lote(lote)
                .quantidadeSistema(quantidade)
                .build();
    }

    /** Saldo da linha (lote, resto sem lote ou produto inteiro) como estava no momento, desfazendo o que veio depois. */
    private BigDecimal saldoEm(InventarioFisico inventario, Long produtoId, Lote lote, Instant momento) {
        Long depositoId = inventario.getDeposito().getId();
        boolean resto = lote == null
                && itemRepository.existsByInventarioIdAndProdutoIdAndLoteIsNotNull(inventario.getId(), produtoId);
        BigDecimal atual;
        if (lote != null) {
            atual = saldoLoteRepository.findByProdutoIdAndDepositoIdAndLoteId(produtoId, depositoId, lote.getId())
                    .map(SaldoEstoqueLote::getQuantidade).orElse(BigDecimal.ZERO);
        } else {
            atual = saldoRepository.findByProdutoIdAndDepositoId(produtoId, depositoId)
                    .map(SaldoEstoque::getQuantidade).orElse(BigDecimal.ZERO);
            if (resto) {
                atual = saldoLoteRepository.findByProdutoIdAndDepositoId(produtoId, depositoId).stream()
                        .map(SaldoEstoqueLote::getQuantidade).reduce(atual, BigDecimal::subtract);
            }
        }
        return atual.subtract(movimentoRepository.variacaoDesde(produtoId, depositoId,
                lote == null ? null : lote.getId(), resto, momento));
    }

    private InventarioFisico buscarEmAberto(Long id) {
        InventarioFisico inventario = buscarEntidadeParaAtualizar(id);
        if (inventario.getSituacao() != SituacaoInventario.ABERTO && inventario.getSituacao() != SituacaoInventario.EM_CONTAGEM) {
            throw new ConflictException(EstoqueErrorCode.INVENTARIO_SITUACAO_INVALIDA);
        }
        return inventario;
    }

    @Transactional
    public InventarioFisicoResponse finalizar(Long id, Long usuarioId) {
        InventarioFisico inventario = buscarEntidadeParaAtualizar(id);
        if (inventario.getSituacao() != SituacaoInventario.EM_CONTAGEM && inventario.getSituacao() != SituacaoInventario.ABERTO) {
            throw new ConflictException(EstoqueErrorCode.INVENTARIO_SITUACAO_INVALIDA);
        }

        List<InventarioFisicoItem> itens = itemRepository.findByInventarioId(id);
        for (InventarioFisicoItem item : itens) {
            if (item.getQuantidadeContada() == null) {
                throw new BusinessException(EstoqueErrorCode.INVENTARIO_ITEM_NAO_CONTADO);
            }
        }
        if (itens.stream().anyMatch(item -> item.getQuantidadeDivergencia().signum() != 0)) {
            fechamentoService.exigirAberto(inventario.getDeposito().getEmpresaId(), inventario.getDataCriacao());
        }
        // sobras antes das faltas: trocar de lote não pode passar por um saldo negativo no meio do caminho
        for (InventarioFisicoItem item : itens.stream()
                .sorted(Comparator.comparing(InventarioFisicoItem::getQuantidadeDivergencia).reversed()).toList()) {
            BigDecimal divergencia = item.getQuantidadeDivergencia();
            if (divergencia.signum() == 0) {
                continue;
            }
            movimentoService.registrar(new EstoqueMovimentoRequest(
                    item.getProdutoId(), inventario.getDeposito().getId(), item.getLote() != null ? item.getLote().getId() : null, null,
                    TipoMovimentoEstoque.AJUSTE, divergencia.signum() > 0 ? DirecaoAjuste.ACRESCIMO : DirecaoAjuste.DECRESCIMO,
                    divergencia.abs(), null, OrigemMovimentoEstoque.INVENTARIO, item.getId(), usuarioId,
                    "Ajuste automático — inventário #" + inventario.getId()), usuarioId);
        }

        inventario.setSituacao(SituacaoInventario.FINALIZADO);
        inventario.setDataFechamento(Instant.now());
        return mapper.toResponse(inventario);
    }

    @Transactional
    public InventarioFisicoResponse cancelar(Long id) {
        InventarioFisico inventario = buscarEntidadeParaAtualizar(id);
        if (inventario.getSituacao() == SituacaoInventario.FINALIZADO) {
            throw new ConflictException(EstoqueErrorCode.INVENTARIO_SITUACAO_INVALIDA);
        }
        inventario.setSituacao(SituacaoInventario.CANCELADO);
        return mapper.toResponse(inventario);
    }

    /**
     * A contagem é do total do produto no depósito, mesmo quando o filtro de endereço escolheu os produtos:
     * devolve os endereços fora do filtro, para quem conta não parar na rua filtrada.
     */
    private InventarioFisicoResponse comOutrosEnderecos(InventarioFisico inventario) {
        InventarioFisicoResponse resposta = mapper.toResponse(inventario);
        if (inventario.getEnderecoIds() == null) {
            return resposta;
        }
        Set<Long> filtrados = Arrays.stream(inventario.getEnderecoIds().split(",")).map(Long::valueOf)
                .collect(Collectors.toSet());
        Map<Long, List<String>> outros = saldoEnderecoRepository
                .findByEnderecoDepositoId(inventario.getDeposito().getId()).stream()
                .filter(s -> !filtrados.contains(s.getEndereco().getId()))
                .collect(Collectors.groupingBy(SaldoEndereco::getProdutoId,
                        Collectors.mapping(s -> s.getEndereco().getCodigo(), Collectors.toList())));
        List<InventarioFisicoItemResponse> itens = resposta.itens().stream()
                .map(i -> i.comOutrosEnderecos(outros.getOrDefault(i.produtoId(), List.of()).stream().sorted().toList()))
                .toList();
        return new InventarioFisicoResponse(resposta.id(), resposta.empresaId(), resposta.depositoId(),
                resposta.depositoNome(), resposta.tipo(), resposta.situacao(), resposta.responsavelId(),
                resposta.dataAbertura(), resposta.dataFechamento(), itens, true);
    }

    private void exigirSituacao(InventarioFisico inventario, SituacaoInventario esperada) {
        if (inventario.getSituacao() != esperada) {
            throw new ConflictException(EstoqueErrorCode.INVENTARIO_SITUACAO_INVALIDA);
        }
    }

    private InventarioFisico buscarEntidadeParaAtualizar(Long id) {
        InventarioFisico inventario = repository.buscarParaAtualizar(id).orElseThrow(() -> NotFoundException.of("Inventário físico", id));
        EscopoEmpresa.exigir(inventario.getDeposito());
        return inventario;
    }

    private InventarioFisico buscarEntidade(Long id) {
        InventarioFisico inventario = repository.findById(id).orElseThrow(() -> NotFoundException.of("Inventário físico", id));
        EscopoEmpresa.exigir(inventario.getDeposito());
        return inventario;
    }
}
