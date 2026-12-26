package br.com.cactusdigital.erp.estoque.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.estoque.dto.ProdutoKitComponenteRequest;
import br.com.cactusdigital.erp.estoque.dto.ProdutoKitComponenteResponse;
import br.com.cactusdigital.erp.estoque.entity.ProdutoKitComponente;
import br.com.cactusdigital.erp.estoque.exception.EstoqueErrorCode;
import br.com.cactusdigital.erp.estoque.mapper.EstoqueMapper;
import br.com.cactusdigital.erp.estoque.repository.ProdutoKitComponenteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Componentes de kit; a baixa é automática na venda (ver {@link MontagemVendaService}). */
@Service
@RequiredArgsConstructor
public class ProdutoKitService {

    private final ProdutoKitComponenteRepository repository;
    private final EstoqueMapper mapper;

    @Transactional(readOnly = true)
    public java.util.List<ProdutoKitComponenteResponse> listarComponentes(Long produtoKitId) {
        return repository.findByProdutoKitId(produtoKitId).stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public ProdutoKitComponenteResponse adicionarComponente(Long produtoKitId, ProdutoKitComponenteRequest request) {
        if (produtoKitId.equals(request.produtoComponenteId())) {
            throw new BusinessException(EstoqueErrorCode.KIT_COMPONENTE_CIRCULAR);
        }
        ProdutoKitComponente componente = ProdutoKitComponente.builder()
                .produtoKitId(produtoKitId)
                .produtoComponenteId(request.produtoComponenteId())
                .quantidade(request.quantidade())
                .build();
        return mapper.toResponse(repository.save(componente));
    }

    @Transactional
    public void removerComponente(Long produtoKitId, Long componenteId) {
        ProdutoKitComponente componente = repository.findById(componenteId)
                .filter(c -> c.getProdutoKitId().equals(produtoKitId))
                .orElseThrow(() -> NotFoundException.of("Componente do kit", componenteId));
        repository.delete(componente);
    }
}
