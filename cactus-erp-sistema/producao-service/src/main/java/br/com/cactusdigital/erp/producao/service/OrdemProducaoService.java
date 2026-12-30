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
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    @Transactional
    public OrdemResponse criar(OrdemRequest request) {
        FichaTecnica ficha = fichaService.entidade(request.fichaId());
        if (ficha.getSituacao() != Situacao.ATIVO || ficha.getTipo() != TipoFicha.PRODUCAO || !ficha.vigenteEm(LocalDate.now())) {
            throw new BusinessException(ProducaoErrorCode.FICHA_NAO_PRODUZIVEL);
        }
        validarDeposito(request.depositoInsumoId(), ficha.getEmpresaId());
        validarDeposito(request.depositoAcabadoId(), ficha.getEmpresaId());
        produtoCatalogo.exigirAtivos(java.util.stream.Stream.concat(java.util.stream.Stream.of(ficha.getProdutoId()),
                ficha.getItens().stream().map(i -> i.getProdutoId())).toList());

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
        var custo = custoService.calcular(ficha.getId(), request.quantidade());
        ordem.setCustoPrevistoUnitario(custo.completo() ? custo.custoUnitario() : null);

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

    @Transactional
    public OrdemResponse liberar(Long id) {
        OrdemProducao ordem = travar(id);
        OrdemResponse resposta = mudar(ordem, SituacaoOrdem.LIBERADA, EnumSet.of(SituacaoOrdem.PLANEJADA));
        estoque.reservar(id, ordem.getMateriais().stream()
                .filter(m -> m.getQuantidadePrevista().signum() > 0)
                .map(m -> new ItemReserva(m.getProdutoId(), ordem.getDepositoInsumoId(), m.getQuantidadePrevista()))
                .toList());
        return resposta;
    }

    @Transactional
    public OrdemResponse concluir(Long id) {
        OrdemProducao ordem = travar(id);
        exigirSemPendencia(id);
        OrdemResponse resposta = mudar(ordem, SituacaoOrdem.CONCLUIDA, EnumSet.of(SituacaoOrdem.EM_PRODUCAO));
        estoque.reservar(id, List.of());
        return resposta;
    }

    @Transactional
    public OrdemResponse cancelar(Long id) {
        OrdemProducao ordem = travar(id);
        if (apontamentoRepository.existsByOrdemIdAndSituacaoIn(id,
                EnumSet.of(SituacaoApontamento.PENDENTE, SituacaoApontamento.CONCLUIDO, SituacaoApontamento.ESTORNANDO))) {
            throw new BusinessException(ProducaoErrorCode.ORDEM_COM_APONTAMENTO);
        }
        OrdemResponse resposta = mudar(ordem, SituacaoOrdem.CANCELADA,
                EnumSet.of(SituacaoOrdem.PLANEJADA, SituacaoOrdem.LIBERADA, SituacaoOrdem.EM_PRODUCAO));
        estoque.reservar(id, List.of());
        return resposta;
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

    private OrdemResponse mudar(OrdemProducao ordem, SituacaoOrdem nova, EnumSet<SituacaoOrdem> de) {
        if (!de.contains(ordem.getSituacao())) {
            throw new BusinessException(ProducaoErrorCode.ORDEM_SITUACAO_INVALIDA);
        }
        ordem.setSituacao(nova);
        return completa(ordem);
    }

    private void validarDeposito(Long depositoId, Long empresaId) {
        if (!empresaId.equals(estoque.empresaDoDeposito(depositoId))) {
            throw new BusinessException(ProducaoErrorCode.DEPOSITO_INVALIDO);
        }
    }
}
