package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.producao.client.ProdutoCatalogo;
import br.com.cactusdigital.erp.producao.client.ProdutoInfo;
import br.com.cactusdigital.erp.producao.dto.FichaItemRequest;
import br.com.cactusdigital.erp.producao.dto.FichaRequest;
import br.com.cactusdigital.erp.producao.dto.FichaResponse;
import br.com.cactusdigital.erp.producao.entity.CentroTrabalho;
import br.com.cactusdigital.erp.producao.entity.FichaOperacao;
import br.com.cactusdigital.erp.producao.entity.FichaTecnica;
import br.com.cactusdigital.erp.producao.entity.FichaTecnicaItem;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import br.com.cactusdigital.erp.producao.exception.ProducaoErrorCode;
import br.com.cactusdigital.erp.producao.mapper.FichaMapper;
import br.com.cactusdigital.erp.producao.repository.FichaTecnicaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import br.com.cactusdigital.erp.producao.client.EstoqueMovimentos;
import java.math.RoundingMode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FichaTecnicaService {

    private final FichaTecnicaRepository repository;
    private final ProdutoCatalogo catalogo;
    private final ConversorUnidade conversor;
    private final DetectorCiclo detectorCiclo;
    private final FichaMapper mapper;
    private final CentroTrabalhoService centros;
    private final EstoqueMovimentos estoque;

    @Transactional(readOnly = true)
    public Page<FichaResponse> listar(Long empresaId, Long produtoId, TipoFicha tipo, Situacao situacao, String descricao,
            Pageable pageable) {
        return repository.buscar(empresaId, produtoId, tipo, situacao, descricao, pageable).map(mapper::resumo);
    }

    @Transactional(readOnly = true)
    public FichaResponse buscar(Long id) {
        return mapper.completa(entidade(id));
    }

    @Transactional
    public FichaResponse criar(FichaRequest request) {
        catalogo.exigirAtivos(java.util.List.of(request.produtoId()));
        FichaTecnica ficha = new FichaTecnica();
        ficha.setEmpresaId(request.empresaId());
        ficha.setProdutoId(request.produtoId());
        ficha.setVersao(repository.ultimaVersao(request.empresaId(), request.produtoId()) + 1);
        preencher(ficha, request);
        FichaTecnica salva = repository.save(ficha);
        publicarMontagem(salva, false);
        return mapper.completa(salva);
    }

    @Transactional
    public FichaResponse atualizar(Long id, FichaRequest request) {
        FichaTecnica ficha = entidade(id);
        if (!ficha.getEmpresaId().equals(request.empresaId()) || !ficha.getProdutoId().equals(request.produtoId())) {
            throw new BusinessException(ProducaoErrorCode.FICHA_PRODUTO_IMUTAVEL);
        }
        boolean eraMontagem = ficha.getTipo() == TipoFicha.MONTAGEM_VENDA;
        preencher(ficha, request);
        repository.flush();
        publicarMontagem(ficha, eraMontagem);
        return mapper.completa(ficha);
    }

    /** Copia a ficha para a próxima versão, vigente a partir de hoje; a anterior fica como histórico. */
    @Transactional
    public FichaResponse novaVersao(Long id) {
        FichaTecnica origem = entidade(id);
        catalogo.exigirAtivos(java.util.stream.Stream.concat(java.util.stream.Stream.of(origem.getProdutoId()),
                origem.getItens().stream().map(FichaTecnicaItem::getProdutoId)).toList());
        FichaTecnica nova = new FichaTecnica();
        nova.setEmpresaId(origem.getEmpresaId());
        nova.setProdutoId(origem.getProdutoId());
        nova.setVersao(repository.ultimaVersao(origem.getEmpresaId(), origem.getProdutoId()) + 1);
        nova.setDescricao(origem.getDescricao());
        nova.setTipo(origem.getTipo());
        nova.setRendimento(origem.getRendimento());
        nova.setUnidade(origem.getUnidade());
        nova.setVigenciaInicio(LocalDate.now());
        nova.setObservacao(origem.getObservacao());
        for (FichaTecnicaItem item : origem.getItens()) {
            FichaTecnicaItem copia = new FichaTecnicaItem();
            copia.setProdutoId(item.getProdutoId());
            copia.setQuantidade(item.getQuantidade());
            copia.setUnidade(item.getUnidade());
            copia.setFatorConversao(item.getFatorConversao());
            copia.setPerdaPercentual(item.getPerdaPercentual());
            nova.adicionarItem(copia);
        }
        for (FichaOperacao operacao : origem.getOperacoes()) {
            nova.adicionarOperacao(operacao(operacao.getCentro(), operacao.getDescricao(),
                    operacao.getTempoPreparacaoMin(), operacao.getTempoExecucaoMin()));
        }
        validarCiclo(nova, null);
        FichaTecnica salva = repository.save(nova);
        publicarMontagem(salva, false);
        return mapper.completa(salva);
    }

    @Transactional
    public FichaResponse alterarSituacao(Long id, Situacao situacao) {
        FichaTecnica ficha = entidade(id);
        ficha.setSituacao(situacao);
        if (situacao == Situacao.ATIVO) {
            validarCiclo(ficha, id);
        }
        publicarMontagem(ficha, false);
        return mapper.completa(ficha);
    }

    @Transactional
    public void excluir(Long id) {
        FichaTecnica ficha = entidade(id);
        repository.delete(ficha);
        publicarMontagem(ficha, false);
    }

    /** Envia ao estoque as fichas ativas de montagem do produto; é o que a venda usa para baixar os insumos. */
    private void publicarMontagem(FichaTecnica ficha, boolean eraMontagem) {
        if (ficha.getTipo() != TipoFicha.MONTAGEM_VENDA && !eraMontagem) {
            return;
        }
        repository.flush();
        publicarComposicao(ficha.getEmpresaId(), ficha.getProdutoId());
    }

    /**
     * Reenvia ao estoque a composição de todos os produtos com ficha de montagem (fichas salvas antes da baixa na
     * venda, ou estoque fora de sincronia). Idempotente: cada envio substitui a composição do produto.
     */
    @Transactional(readOnly = true)
    public int republicarMontagem(Long empresaId) {
        List<Long> produtos = repository.produtosComFicha(empresaId, TipoFicha.MONTAGEM_VENDA);
        produtos.forEach(produtoId -> publicarComposicao(empresaId, produtoId));
        return produtos.size();
    }

    private void publicarComposicao(Long empresaId, Long produtoId) {
        List<EstoqueMovimentos.ItemComposicao> itens = repository
                .buscar(empresaId, produtoId, TipoFicha.MONTAGEM_VENDA, Situacao.ATIVO, null, Pageable.unpaged())
                .stream()
                .flatMap(f -> f.getItens().stream().map(i -> new EstoqueMovimentos.ItemComposicao(i.getProdutoId(),
                        i.consumoBruto().divide(f.getRendimento(), 9, RoundingMode.HALF_UP),
                        f.getVersao(), f.getVigenciaInicio(), f.getVigenciaFim())))
                .toList();
        estoque.publicarComposicao(new EstoqueMovimentos.Composicao(empresaId, produtoId, itens));
    }

    FichaTecnica entidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Ficha técnica", id));
    }

    private void preencher(FichaTecnica ficha, FichaRequest request) {
        LocalDate inicio = request.vigenciaInicio() != null ? request.vigenciaInicio() : LocalDate.now();
        if (request.vigenciaFim() != null && request.vigenciaFim().isBefore(inicio)) {
            throw new BusinessException(ProducaoErrorCode.FICHA_VIGENCIA_INVALIDA);
        }
        ficha.setDescricao(request.descricao().trim());
        ficha.setTipo(request.tipo());
        ficha.setRendimento(request.rendimento());
        ficha.setUnidade(unidadeDe(catalogo.buscar(ficha.getProdutoId())));
        ficha.setVigenciaInicio(inicio);
        ficha.setVigenciaFim(request.vigenciaFim());
        ficha.setObservacao(request.observacao());
        ficha.setSituacao(request.situacao() != null ? request.situacao() : Situacao.ATIVO);
        ficha.getItens().clear();
        request.itens().forEach(item -> ficha.adicionarItem(item(item)));
        ficha.getOperacoes().clear();
        if (request.operacoes() != null) {
            request.operacoes().forEach(o -> ficha.adicionarOperacao(operacao(centros.entidade(o.centroId(), ficha.getEmpresaId()),
                    o.descricao().trim(), o.tempoPreparacaoMin() != null ? o.tempoPreparacaoMin() : BigDecimal.ZERO,
                    o.tempoExecucaoMin())));
        }
        validarCiclo(ficha, ficha.getId());
    }

    private void validarCiclo(FichaTecnica ficha, Long ignorar) {
        detectorCiclo.validar(ficha.getEmpresaId(), ficha.getProdutoId(),
                ficha.getItens().stream().map(FichaTecnicaItem::getProdutoId).toList(), ignorar);
    }

    private FichaTecnicaItem item(FichaItemRequest request) {
        catalogo.exigirAtivos(java.util.List.of(request.produtoId()));
        String unidadeEstoque = unidadeDe(catalogo.buscar(request.produtoId()));
        String unidade = request.unidade() == null || request.unidade().isBlank()
                ? unidadeEstoque : request.unidade().trim().toUpperCase();
        FichaTecnicaItem item = new FichaTecnicaItem();
        item.setProdutoId(request.produtoId());
        item.setQuantidade(request.quantidade());
        item.setUnidade(unidade);
        item.setFatorConversao(conversor.fator(unidade, unidadeEstoque, request.fatorConversao()));
        item.setPerdaPercentual(request.perdaPercentual() != null ? request.perdaPercentual() : BigDecimal.ZERO);
        return item;
    }

    private static FichaOperacao operacao(CentroTrabalho centro, String descricao, BigDecimal preparacao, BigDecimal execucao) {
        FichaOperacao operacao = new FichaOperacao();
        operacao.setCentro(centro);
        operacao.setDescricao(descricao);
        operacao.setTempoPreparacaoMin(preparacao);
        operacao.setTempoExecucaoMin(execucao);
        return operacao;
    }

    private static String unidadeDe(ProdutoInfo produto) {
        if (produto.produtoUnidadeSigla() == null || produto.produtoUnidadeSigla().isBlank()) {
            throw new BusinessException(ProducaoErrorCode.PRODUTO_SEM_UNIDADE, "Produto " + produto.nome() + " sem unidade de medida");
        }
        return produto.produtoUnidadeSigla().trim().toUpperCase();
    }
}
