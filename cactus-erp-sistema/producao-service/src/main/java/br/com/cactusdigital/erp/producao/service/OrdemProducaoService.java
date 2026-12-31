package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.producao.client.EstoqueMovimentos.ItemReserva;
import br.com.cactusdigital.erp.producao.client.EstoqueMovimentos;
import br.com.cactusdigital.erp.producao.dto.DisponibilidadeResponse;
import br.com.cactusdigital.erp.producao.dto.OrdemRequest;
import br.com.cactusdigital.erp.producao.dto.OrdemResponse;
import br.com.cactusdigital.erp.producao.dto.ProducaoProdutoResponse;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.entity.OrdemProducao;
import br.com.cactusdigital.erp.producao.entity.OrigemOrdem;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoOrdem;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.mapper.OrdemMapper;
import br.com.cactusdigital.erp.producao.repository.ApontamentoRepository;
import br.com.cactusdigital.erp.producao.repository.OrdemProducaoRepository;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Ciclo de vida da ordem. O empenho é lógico: o previsto ainda não consumido das ordens liberadas. */
@Service
@RequiredArgsConstructor
public class OrdemProducaoService {

    private final OrdemProducaoRepository repository;
    private final ApontamentoRepository apontamentoRepository;
    private final FichaTecnicaService fichaService;
    private final CustoService custoService;
    private final EstoqueMovimentos estoque;
    private final OrdemMapper mapper;
    private final TransactionTemplate transacao;
    private final br.com.cactusdigital.erp.producao.client.ProdutoCatalogo produtoCatalogo;

    @Transactional(readOnly = true)
    public Page<OrdemResponse> listar(Long empresaId, SituacaoOrdem situacao, Long produtoId, Pageable pageable) {
        return repository.buscar(empresaId, situacao, produtoId, pageable).map(mapper::resumo);
    }

    @Transactional(readOnly = true)
    public List<ProducaoProdutoResponse> producaoPorProduto(Long empresaId, Instant desde) {
        return apontamentoRepository.somarPorProduto(empresaId, SituacaoApontamento.CONCLUIDO, desde);
    }

    @Transactional(readOnly = true)
    public OrdemResponse buscar(Long id) {
        return completa(entidade(id));
    }

    /** Só antes de liberar: depois disso a própria reserva da ordem já saiu do saldo livre. */
    @Transactional(readOnly = true)
    public List<DisponibilidadeResponse> disponibilidade(Long id) {
        OrdemProducao ordem = entidade(id);
        if (ordem.getSituacao() != SituacaoOrdem.PLANEJADA) {
            throw new BusinessException(ProducaoErrorCode.ORDEM_SITUACAO_INVALIDA);
        }
        return ordem.getMateriais().stream().map(m -> {
            BigDecimal livre = estoque.disponivel(m.getProdutoId(), ordem.getDepositoInsumoId()).max(BigDecimal.ZERO);
            return new DisponibilidadeResponse(m.getProdutoId(), m.getQuantidadePrevista(), livre,
                    m.getQuantidadePrevista().subtract(livre).max(BigDecimal.ZERO));
        }).toList();
    }

    /** As consultas ao estoque e ao cadastro ficam entre uma transação de leitura e a de gravação. */
    public OrdemResponse criar(OrdemRequest request) {
        Dados dados = transacao.execute(status -> {
            FichaTecnica ficha = produzivel(request.fichaId());
            return new Dados(ficha.getEmpresaId(), java.util.stream.Stream.concat(
                    java.util.stream.Stream.of(ficha.getProdutoId()),
                    ficha.getItens().stream().map(i -> i.getProdutoId())).toList());
        });
        validarDeposito(request.depositoInsumoId(), dados.empresaId());
        validarDeposito(request.depositoAcabadoId(), dados.empresaId());
        produtoCatalogo.exigirAtivos(dados.produtoIds());
        var custo = custoService.calcular(request.fichaId(), request.quantidade());
        BigDecimal previsto = custo.completo() ? custo.custoUnitario() : null;
        return transacao.execute(status -> gravar(request, previsto));
    }

    private record Dados(Long empresaId, List<Long> produtoIds) {
    }

    private FichaTecnica produzivel(Long fichaId) {
        FichaTecnica ficha = fichaService.entidade(fichaId);
        if (ficha.getSituacao() != Situacao.ATIVO || ficha.getTipo() != TipoFicha.PRODUCAO || !ficha.vigenteEm(LocalDate.now())) {
            throw new BusinessException(ProducaoErrorCode.FICHA_NAO_PRODUZIVEL);
        }
        return ficha;
    }

    private OrdemResponse gravar(OrdemRequest request, BigDecimal custoPrevisto) {
        FichaTecnica ficha = produzivel(request.fichaId());
        OrdemProducao ordem = new OrdemProducao();
        ordem.setEmpresaId(ficha.getEmpresaId());
        ordem.setFichaId(ficha.getId());
        ordem.setProdutoId(ficha.getProdutoId());
        ordem.setDepositoInsumoId(request.depositoInsumoId());
        ordem.setDepositoAcabadoId(request.depositoAcabadoId());
        ordem.setQuantidadePlanejada(request.quantidade());
        ordem.setOrigem(request.origem() != null ? request.origem() : OrigemOrdem.MANUAL);
        ordem.setOrigemId(request.origemId());
        ordem.setDataPrevista(request.dataPrevista());
        ordem.setObservacao(request.observacao());
        ordem.setCustoPrevistoUnitario(custoPrevisto);

        // Só o primeiro nível: intermediário com ficha própria é estocado e tem a sua ordem.
        BigDecimal execucoes = request.quantidade().divide(ficha.getRendimento(), MathContext.DECIMAL64);
        Map<Long, BigDecimal> materiais = new LinkedHashMap<>();
        ficha.getItens().forEach(item -> materiais.merge(item.getProdutoId(),
                item.consumoBruto().multiply(execucoes, MathContext.DECIMAL64), BigDecimal::add));
        materiais.forEach((produtoId, quantidade) -> ordem.adicionarMaterial(produtoId,
                quantidade.setScale(6, RoundingMode.HALF_UP)));
        ficha.getOperacoes().forEach(o -> ordem.adicionarOperacao(o.getCentro(), o.getDescricao(),
                o.minutos(execucoes).setScale(4, RoundingMode.HALF_UP)));
        return mapper.completa(repository.save(ordem), List.of());
    }

    public OrdemResponse liberar(Long id) {
        return transitar(id, SituacaoOrdem.LIBERADA, EnumSet.of(SituacaoOrdem.PLANEJADA), ordem -> { });
    }

    public OrdemResponse concluir(Long id) {
        return transitar(id, SituacaoOrdem.CONCLUIDA, EnumSet.of(SituacaoOrdem.EM_PRODUCAO),
                ordem -> exigirSemPendencia(id));
    }

    public OrdemResponse cancelar(Long id) {
        return transitar(id, SituacaoOrdem.CANCELADA,
                EnumSet.of(SituacaoOrdem.PLANEJADA, SituacaoOrdem.LIBERADA, SituacaoOrdem.EM_PRODUCAO), ordem -> {
                    if (apontamentoRepository.existsByOrdemIdAndSituacaoIn(id, EnumSet.of(SituacaoApontamento.PENDENTE,
                            SituacaoApontamento.CONCLUIDO, SituacaoApontamento.ESTORNANDO))) {
                        throw new BusinessException(ProducaoErrorCode.ORDEM_COM_APONTAMENTO);
                    }
                });
    }

    /** @param depois reserva da nova situação; @param antes reserva a repor se a mudança não for gravada. */
    private record Transicao(Instant marca, List<ItemReserva> depois, List<ItemReserva> antes) {
    }

    /**
     * Marca a ordem, ajusta a reserva no estoque fora da transação e só então grava a situação. A reserva é
     * substituída inteira a cada chamada: repetir é seguro, e na falha (inclusive resposta perdida) volta a anterior.
     */
    private OrdemResponse transitar(Long id, SituacaoOrdem nova, EnumSet<SituacaoOrdem> de,
            java.util.function.Consumer<OrdemProducao> exigencia) {
        Transicao t = transacao.execute(status -> {
            OrdemProducao ordem = travar(id);
            exigirSemTransicao(ordem);
            exigencia.accept(ordem);
            if (!de.contains(ordem.getSituacao())) {
                throw new BusinessException(ProducaoErrorCode.ORDEM_SITUACAO_INVALIDA);
            }
            List<ItemReserva> depois = nova == SituacaoOrdem.LIBERADA ? empenho(ordem) : List.of();
            List<ItemReserva> antes = ordem.getSituacao() == SituacaoOrdem.PLANEJADA ? List.of() : empenho(ordem);
            Instant marca = Instant.now().truncatedTo(ChronoUnit.MICROS);
            ordem.setTransicaoIniciadaEm(marca);
            return new Transicao(marca, depois, antes);
        });
        try {
            estoque.reservar(id, t.depois());
            return transacao.execute(status -> {
                OrdemProducao ordem = travar(id);
                if (!t.marca().equals(ordem.getTransicaoIniciadaEm())) {
                    throw new ConflictException(ProducaoErrorCode.ORDEM_TRANSICAO_EM_ANDAMENTO);
                }
                ordem.setSituacao(nova);
                ordem.setTransicaoIniciadaEm(null);
                return completa(ordem);
            });
        } catch (RuntimeException falha) {
            desfazer(id, t, falha);
            throw falha;
        }
    }

    private void desfazer(Long id, Transicao t, RuntimeException falha) {
        // outra operação assumiu a ordem: a reserva agora é dela
        if (!transacao.execute(status -> t.marca().equals(travar(id).getTransicaoIniciadaEm()))) {
            return;
        }
        try {
            estoque.reservar(id, t.antes());
        } catch (RuntimeException aoRepor) {
            falha.addSuppressed(aoRepor); // repetir a operação acerta a reserva
        }
        try {
            transacao.executeWithoutResult(status -> {
                OrdemProducao ordem = travar(id);
                if (t.marca().equals(ordem.getTransicaoIniciadaEm())) {
                    ordem.setTransicaoIniciadaEm(null);
                }
            });
        } catch (RuntimeException aoLiberar) {
            falha.addSuppressed(aoLiberar); // a marca expira sozinha
        }
    }

    /** Previsto ainda não consumido pelos apontamentos concluídos. */
    private List<ItemReserva> empenho(OrdemProducao ordem) {
        Map<Long, BigDecimal> consumido = apontamentoRepository
                .findByOrdemIdInAndSituacao(List.of(ordem.getId()), SituacaoApontamento.CONCLUIDO).stream()
                .flatMap(a -> a.getConsumos().stream())
                .collect(java.util.stream.Collectors.toMap(c -> c.getProdutoId(), c -> c.getQuantidade(), BigDecimal::add));
        return ordem.getMateriais().stream()
                .map(m -> new ItemReserva(m.getProdutoId(), ordem.getDepositoInsumoId(), m.getQuantidadePrevista()
                        .subtract(consumido.getOrDefault(m.getProdutoId(), BigDecimal.ZERO))))
                .filter(i -> i.quantidade().signum() > 0)
                .toList();
    }

    void exigirSemTransicao(OrdemProducao ordem) {
        if (ordem.transicaoEmAndamento()) {
            throw new ConflictException(ProducaoErrorCode.ORDEM_TRANSICAO_EM_ANDAMENTO);
        }
    }

    OrdemProducao travar(Long id) {
        return repository.travar(id).orElseThrow(() -> NotFoundException.of("Ordem de produção", id));
    }

    void exigirSemPendencia(Long ordemId) {
        if (apontamentoRepository.existsByOrdemIdAndSituacaoIn(ordemId,
                EnumSet.of(SituacaoApontamento.PENDENTE, SituacaoApontamento.ESTORNANDO))) {
            throw new BusinessException(ProducaoErrorCode.APONTAMENTO_PENDENTE);
        }
    }

    private OrdemProducao entidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Ordem de produção", id));
    }

    private OrdemResponse completa(OrdemProducao ordem) {
        return mapper.completa(ordem, apontamentoRepository.findByOrdemIdOrderById(ordem.getId()));
    }

    private void validarDeposito(Long depositoId, Long empresaId) {
        if (!empresaId.equals(estoque.empresaDoDeposito(depositoId))) {
            throw new BusinessException(ProducaoErrorCode.DEPOSITO_INVALIDO);
        }
    }
}
