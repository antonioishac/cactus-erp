package br.com.cactusdigital.erp.cadastro.service;

import br.com.cactusdigital.erp.cadastro.dto.ProdutoRotulagemDTO;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoRotulagem;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRotulagemRepository;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ProdutoRotulagemService {

    private final ProdutoRotulagemRepository repository;
    private final ProdutoRepository produtoRepository;

    @Transactional(readOnly = true)
    public Optional<ProdutoRotulagemDTO> buscar(Long produtoId) {
        return repository.findByProdutoId(produtoId).map(this::paraDto);
    }

    public ProdutoRotulagemDTO salvar(Long produtoId, ProdutoRotulagemDTO dto) {
        if (!produtoRepository.existsById(produtoId)) {
            throw NotFoundException.of("Produto", produtoId);
        }
        ProdutoRotulagem rotulagem = repository.findByProdutoId(produtoId).orElseGet(ProdutoRotulagem::new);
        rotulagem.setProdutoId(produtoId);
        BeanUtils.copyProperties(dto, rotulagem);
        return paraDto(repository.save(rotulagem));
    }

    private ProdutoRotulagemDTO paraDto(ProdutoRotulagem r) {
        return new ProdutoRotulagemDTO(r.getUnidadeBase(), r.getPorcao(), r.getMedidaCaseira(), r.getPorcoesEmbalagem(),
                r.getValorEnergetico(), r.getCarboidratos(), r.getAcucaresTotais(), r.getAcucaresAdicionados(),
                r.getProteinas(), r.getGordurasTotais(), r.getGordurasSaturadas(), r.getGordurasTrans(), r.getFibra(),
                r.getSodio(), r.getIngredientes(), r.getAlergenicos(), r.getPodeConter(), r.getContemGluten(),
                r.getContemLactose(), r.getConservacao(), r.isAltoAcucar(), r.isAltoGorduraSaturada(), r.isAltoSodio());
    }
}
