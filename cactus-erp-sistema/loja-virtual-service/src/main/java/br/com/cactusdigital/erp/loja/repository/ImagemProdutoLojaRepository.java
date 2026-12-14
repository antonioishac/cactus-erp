package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.ImagemProdutoLoja;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImagemProdutoLojaRepository extends JpaRepository<ImagemProdutoLoja, Long> {

    List<ImagemProdutoLoja> findByProdutoLojaIdOrderByOrdemAscIdAsc(Long produtoLojaId);

    List<ImagemProdutoLoja> findByProdutoLojaIdInOrderByOrdemAscIdAsc(Collection<Long> produtoLojaIds);

    Optional<ImagemProdutoLoja> findByIdAndProdutoLojaId(Long id, Long produtoLojaId);
}
