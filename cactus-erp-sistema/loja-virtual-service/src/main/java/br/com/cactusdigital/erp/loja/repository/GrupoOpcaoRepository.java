package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.GrupoOpcao;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GrupoOpcaoRepository extends JpaRepository<GrupoOpcao, Long> {

    List<GrupoOpcao> findByProdutoLojaIdOrderByOrdemAscIdAsc(Long produtoLojaId);
}
