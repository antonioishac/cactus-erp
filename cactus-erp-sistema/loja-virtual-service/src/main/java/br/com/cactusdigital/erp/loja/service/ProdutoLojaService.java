package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.loja.dto.ProdutoLojaRequest;
import br.com.cactusdigital.erp.loja.dto.ProdutoLojaResponse;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.mapper.LojaVirtualMapper;
import br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Produto ("modelo") — ver Javadoc de {@link ProdutoLoja}. Nasce sem variantes — adicione via {@code VarianteProdutoLojaService}. */
@Service
@RequiredArgsConstructor
public class ProdutoLojaService {

    private final ProdutoLojaRepository repository;
    private final br.com.cactusdigital.erp.loja.config.EscopoLoja escopo;
    private final CategoriaLojaService categoriaLojaService;
    private final LojaVirtualMapper mapper;
    private final br.com.cactusdigital.erp.loja.repository.ImagemProdutoLojaRepository imagemRepository;
    private final ImagemStorageService imagemStorage;
    private final br.com.cactusdigital.erp.loja.repository.LojaRepository lojaRepository;

    /** Limite de produtos por plano; 0 = sem limite. */
    @org.springframework.beans.factory.annotation.Value("${cactus.loja.plano.limite-produtos.basico:200}")
    private long limiteBasico;
    @org.springframework.beans.factory.annotation.Value("${cactus.loja.plano.limite-produtos.intermediario:2000}")
    private long limiteIntermediario;
    @org.springframework.beans.factory.annotation.Value("${cactus.loja.plano.limite-produtos.premium:0}")
    private long limitePremium;

    private void exigirEspacoNoPlano(Long lojaId) {
        var loja = lojaRepository.findById(lojaId).orElseThrow(() -> NotFoundException.of("Loja", lojaId));
        long limite = switch (loja.getPlanoAssinatura()) {
            case BASICO -> limiteBasico;
            case INTERMEDIARIO -> limiteIntermediario;
            case PREMIUM -> limitePremium;
        };
        if (limite > 0 && repository.countByLojaId(lojaId) >= limite) {
            throw new br.com.cactusdigital.erp.common.exception.BusinessException(
                    br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode.PLANO_LIMITE_PRODUTOS);
        }
    }

    @Transactional(readOnly = true)
    public Page<ProdutoLojaResponse> listar(Long lojaId, Pageable pageable) {
        lojaId = escopo.resolver(lojaId);
        Page<ProdutoLoja> pagina = lojaId != null ? repository.findByLojaId(lojaId, pageable) : repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, ProdutoLoja::getId, repository::buscarComVariantes, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public ProdutoLojaResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    @Transactional
    public ProdutoLojaResponse criar(ProdutoLojaRequest request) {
        escopo.exigir(request.lojaId());
        exigirEspacoNoPlano(request.lojaId());
        ProdutoLoja produto = mapper.toEntity(request);
        produto.setCategoriaLoja(categoriaLojaService.buscarEntidade(request.categoriaLojaId()));
        return mapper.toResponse(repository.save(produto));
    }

    @Transactional
    public ProdutoLojaResponse atualizar(Long id, ProdutoLojaRequest request) {
        ProdutoLoja produto = buscarEntidade(id);
        mapper.atualizar(request, produto);
        produto.setCategoriaLoja(categoriaLojaService.buscarEntidade(request.categoriaLojaId()));
        return mapper.toResponse(produto);
    }

    @Transactional
    public void excluir(Long id) {
        ProdutoLoja produto = buscarEntidade(id);
        var chaves = imagemRepository.findByProdutoLojaIdOrderByOrdemAscIdAsc(id).stream()
                .map(i -> i.getChave())
                .toList();
        repository.delete(produto);
        org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                new org.springframework.transaction.support.TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        chaves.forEach(imagemStorage::remover);
                    }
                });
    }

    ProdutoLoja buscarEntidade(Long id) {
        ProdutoLoja produto = repository.findById(id).orElseThrow(() -> NotFoundException.of("Produto da loja", id));
        escopo.exigir(produto.getLojaId());
        return produto;
    }
}
