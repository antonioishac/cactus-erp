package br.com.cactusdigital.erp.cadastro.repository;

import br.com.cactusdigital.erp.cadastro.entity.ProdutoPrecoHistorico;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProdutoPrecoHistoricoRepository extends JpaRepository<ProdutoPrecoHistorico, Long> {

    List<ProdutoPrecoHistorico> findTop100ByProdutoIdOrderByIdDesc(Long produtoId);
}
