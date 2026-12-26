package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.EnderecoRequest;
import br.com.cactusdigital.erp.estoque.dto.EnderecoResponse;
import br.com.cactusdigital.erp.estoque.dto.LocalizacaoResponse;
import br.com.cactusdigital.erp.estoque.dto.MovimentacaoEnderecoRequest;
import br.com.cactusdigital.erp.estoque.dto.SugestaoEnderecoResponse;
import br.com.cactusdigital.erp.estoque.entity.TipoEndereco;
import br.com.cactusdigital.erp.estoque.dto.SaldoEnderecadoResponse;
import br.com.cactusdigital.erp.estoque.dto.SaldoEnderecoRequest;
import br.com.cactusdigital.erp.estoque.dto.SaldoEnderecoResponse;
import br.com.cactusdigital.erp.estoque.entity.EnderecoEstoque;
import br.com.cactusdigital.erp.estoque.entity.SaldoEndereco;
import br.com.cactusdigital.erp.estoque.entity.SaldoEstoque;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.repository.DepositoRepository;
import br.com.cactusdigital.erp.estoque.repository.EnderecoEstoqueRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEnderecoRepository;
import br.com.cactusdigital.erp.estoque.repository.SaldoEstoqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Endereços e saldo por endereço. Ordem de travamento: saldo → endereço. */
@Service
@RequiredArgsConstructor
public class EnderecoEstoqueService {

    private final EnderecoEstoqueRepository repository;
    private final SaldoEnderecoRepository saldoEnderecoRepository;
    private final SaldoEstoqueRepository saldoRepository;
    private final DepositoRepository depositoRepository;

    @Transactional(readOnly = true)
    public List<EnderecoResponse> listar(Long depositoId) {
        exigirDeposito(depositoId);
        return repository.findByDepositoIdOrderByRuaAscPredioAscNivelAscPosicaoAsc(depositoId).stream()
                .map(EnderecoEstoqueService::resposta).toList();
    }

    @Transactional
    public EnderecoResponse criar(EnderecoRequest request) {
        exigirDeposito(request.depositoId());
        EnderecoEstoque endereco = new EnderecoEstoque();
        endereco.setDepositoId(request.depositoId());
        preencher(endereco, request);
        return resposta(repository.save(endereco));
    }

    @Transactional
    public EnderecoResponse atualizar(Long id, EnderecoRequest request) {
        EnderecoEstoque endereco = buscar(id);
        preencher(endereco, request);
        return resposta(endereco);
    }

    @Transactional
    public void excluir(Long id) {
        EnderecoEstoque endereco = buscar(id);
        if (saldoEnderecoRepository.existsByEnderecoId(id)) {
            throw new BusinessException(EstoqueErrorCode.ENDERECO_COM_SALDO);
        }
        repository.delete(endereco);
    }

    /** Transacional de escrita porque as leituras travam as linhas. */
    @Transactional
    public SaldoEnderecadoResponse saldos(Long produtoId, Long depositoId) {
        exigirDeposito(depositoId);
        BigDecimal fisico = saldoRepository.buscarParaAtualizar(produtoId, depositoId)
                .map(SaldoEstoque::getQuantidade).orElse(BigDecimal.ZERO);
        List<SaldoEndereco> linhas = saldoEnderecoRepository.travarDoProduto(produtoId, depositoId);
        return new SaldoEnderecadoResponse(linhas.stream().map(s -> new SaldoEnderecoResponse(
                s.getEndereco().getId(), s.getEndereco().getCodigo(), s.getQuantidade())).toList(),
                fisico.subtract(soma(linhas)).max(BigDecimal.ZERO));
    }

    /** Define quanto do produto está no endereço (zero remove). Não movimenta o estoque do depósito. */
    @Transactional
    public void definirSaldo(Long enderecoId, SaldoEnderecoRequest request) {
        Long depositoId = repository.depositoDe(enderecoId)
                .orElseThrow(() -> NotFoundException.of("Endereço de estoque", enderecoId));
        exigirDeposito(depositoId);
        SaldoEstoque saldo = saldoRepository.buscarParaAtualizar(request.produtoId(), depositoId).orElseThrow(() ->
                new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, "Produto sem saldo nesse depósito"));
        EnderecoEstoque endereco = repository.travar(enderecoId)
                .orElseThrow(() -> NotFoundException.of("Endereço de estoque", enderecoId));
        List<SaldoEndereco> doProduto = saldoEnderecoRepository.travarDoProduto(request.produtoId(), depositoId);
        SaldoEndereco linha = doProduto.stream().filter(s -> s.getEndereco().getId().equals(enderecoId))
                .findFirst().orElse(null);
        BigDecimal atual = linha == null ? BigDecimal.ZERO : linha.getQuantidade();
        BigDecimal nova = request.quantidade();
        if (nova.compareTo(atual) > 0) {
            validarAumento(endereco, saldo, doProduto, atual, nova);
        }
        if (nova.signum() == 0) {
            if (linha != null) {
                saldoEnderecoRepository.delete(linha);
            }
            return;
        }
        if (linha == null) {
            linha = new SaldoEndereco();
            linha.setEndereco(endereco);
            linha.setProdutoId(request.produtoId());
        }
        linha.setQuantidade(nova);
        saldoEnderecoRepository.save(linha);
    }

    @Transactional(readOnly = true)
    public List<LocalizacaoResponse> localizar(Long empresaId, List<Long> produtoIds) {
        EscopoEmpresa.exigir(empresaId);
        return saldoEnderecoRepository.localizar(empresaId, produtoIds);
    }

    /**
     * Put-away: endereços de picking/pulmão ativos com espaço que já têm o produto ou estão vazios; primeiro os que
     * já têm, depois picking antes de pulmão.
     */
    @Transactional(readOnly = true)
    public List<SugestaoEnderecoResponse> sugerir(Long produtoId, Long depositoId) {
        exigirDeposito(depositoId);
        Map<Long, List<SaldoEndereco>> ocupacao = saldoEnderecoRepository.findByEnderecoDepositoId(depositoId).stream()
                .collect(Collectors.groupingBy(s -> s.getEndereco().getId()));
        return repository.findByDepositoIdOrderByRuaAscPredioAscNivelAscPosicaoAsc(depositoId).stream()
                .filter(e -> e.isAtivo()
                        && (e.getTipo() == TipoEndereco.PICKING || e.getTipo() == TipoEndereco.PULMAO))
                .sorted(Comparator.comparing(EnderecoEstoque::getTipo))
                .map(e -> {
                    List<SaldoEndereco> linhas = ocupacao.getOrDefault(e.getId(), List.of());
                    boolean temProduto = linhas.stream().anyMatch(s -> s.getProdutoId().equals(produtoId));
                    BigDecimal livre = e.getCapacidade() == null ? null : e.getCapacidade().subtract(soma(linhas));
                    boolean serve = (temProduto || linhas.isEmpty()) && (livre == null || livre.signum() > 0);
                    return serve ? new SugestaoEnderecoResponse(e.getId(), e.getCodigo(), livre, temProduto) : null;
                })
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing((SugestaoEnderecoResponse s) -> !s.jaTemProduto()))
                .limit(5)
                .toList();
    }

    /** Move entre endereços do mesmo depósito; o físico do depósito não muda. */
    @Transactional
    public void mover(MovimentacaoEnderecoRequest request) {
        Long depositoId = depositoDe(request.origemId());
        if (request.origemId().equals(request.destinoId()) || !depositoId.equals(depositoDe(request.destinoId()))) {
            throw new BusinessException(EstoqueErrorCode.ENDERECO_MOVIMENTACAO_INVALIDA);
        }
        exigirDeposito(depositoId);
        saldoRepository.buscarParaAtualizar(request.produtoId(), depositoId);
        // Trava os endereços em ordem de id para duas movimentações cruzadas não se travarem.
        repository.travar(Math.min(request.origemId(), request.destinoId()));
        repository.travar(Math.max(request.origemId(), request.destinoId()));
        List<SaldoEndereco> linhas = saldoEnderecoRepository.travarDoProduto(request.produtoId(), depositoId);
        BigDecimal naOrigem = quantidadeEm(linhas, request.origemId());
        BigDecimal noDestino = quantidadeEm(linhas, request.destinoId());
        if (request.quantidade().compareTo(naOrigem) > 0) {
            throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, "No endereço de origem há "
                    + naOrigem.stripTrailingZeros().toPlainString());
        }
        definirSaldo(request.origemId(),
                new SaldoEnderecoRequest(request.produtoId(), naOrigem.subtract(request.quantidade())));
        definirSaldo(request.destinoId(),
                new SaldoEnderecoRequest(request.produtoId(), noDestino.add(request.quantidade())));
    }

    private Long depositoDe(Long enderecoId) {
        return repository.depositoDe(enderecoId)
                .orElseThrow(() -> NotFoundException.of("Endereço de estoque", enderecoId));
    }

    private static BigDecimal quantidadeEm(List<SaldoEndereco> linhas, Long enderecoId) {
        return soma(linhas.stream().filter(s -> s.getEndereco().getId().equals(enderecoId)).toList());
    }

    /**
     * Chamado pela baixa de estoque: os endereços nunca somam mais que o físico do depósito. Sai primeiro o que
     * não está endereçado; o excedente sai dos endereços mais antigos.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void ajustarAoSaldo(SaldoEstoque saldo) {
        List<SaldoEndereco> linhas = saldoEnderecoRepository.travarDoProduto(saldo.getProdutoId(),
                saldo.getDeposito().getId());
        BigDecimal excedente = soma(linhas).subtract(saldo.getQuantidade().max(BigDecimal.ZERO));
        for (SaldoEndereco linha : linhas) {
            if (excedente.signum() <= 0) {
                return;
            }
            BigDecimal baixa = excedente.min(linha.getQuantidade());
            excedente = excedente.subtract(baixa);
            linha.setQuantidade(linha.getQuantidade().subtract(baixa));
            if (linha.getQuantidade().signum() == 0) {
                saldoEnderecoRepository.delete(linha);
            }
        }
    }

    private void validarAumento(EnderecoEstoque endereco, SaldoEstoque saldo, List<SaldoEndereco> doProduto,
            BigDecimal atual, BigDecimal nova) {
        if (!endereco.isAtivo()) {
            throw new BusinessException(EstoqueErrorCode.ENDERECO_INATIVO);
        }
        BigDecimal livre = saldo.getQuantidade().subtract(soma(doProduto)).add(atual);
        if (nova.compareTo(livre) > 0) {
            throw new BusinessException(EstoqueErrorCode.SALDO_INSUFICIENTE, "Disponível para endereçar: "
                    + livre.max(BigDecimal.ZERO).stripTrailingZeros().toPlainString());
        }
        if (endereco.getCapacidade() != null && soma(saldoEnderecoRepository.travarDoEndereco(endereco.getId()))
                .subtract(atual).add(nova).compareTo(endereco.getCapacidade()) > 0) {
            throw new BusinessException(EstoqueErrorCode.ENDERECO_CAPACIDADE_EXCEDIDA);
        }
    }

    private void preencher(EnderecoEstoque e, EnderecoRequest r) {
        String rua = normalizar(r.rua());
        String predio = normalizar(r.predio());
        String nivel = normalizar(r.nivel());
        String posicao = normalizar(r.posicao());
        boolean mudou = e.getRua() == null || !e.getCodigo().equals(String.join("-", rua, predio, nivel, posicao));
        if (mudou && repository.existsByDepositoIdAndRuaAndPredioAndNivelAndPosicao(e.getDepositoId(), rua, predio,
                nivel, posicao)) {
            throw new BusinessException(EstoqueErrorCode.ENDERECO_DUPLICADO);
        }
        e.setRua(rua);
        e.setPredio(predio);
        e.setNivel(nivel);
        e.setPosicao(posicao);
        e.setTipo(r.tipo());
        e.setCapacidade(r.capacidade());
        e.setAtivo(r.ativo() == null || r.ativo());
    }

    private EnderecoEstoque buscar(Long id) {
        EnderecoEstoque endereco = repository.findById(id)
                .orElseThrow(() -> NotFoundException.of("Endereço de estoque", id));
        exigirDeposito(endereco.getDepositoId());
        return endereco;
    }

    private void exigirDeposito(Long depositoId) {
        EscopoEmpresa.exigir(depositoRepository.findById(depositoId)
                .orElseThrow(() -> NotFoundException.of("Depósito", depositoId)));
    }

    private static String normalizar(String valor) {
        return valor.trim().toUpperCase();
    }

    private static BigDecimal soma(List<SaldoEndereco> linhas) {
        return linhas.stream().map(SaldoEndereco::getQuantidade).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static EnderecoResponse resposta(EnderecoEstoque e) {
        return new EnderecoResponse(e.getId(), e.getDepositoId(), e.getCodigo(), e.getRua(), e.getPredio(),
                e.getNivel(), e.getPosicao(), e.getTipo(), e.getCapacidade(), e.isAtivo());
    }
}
