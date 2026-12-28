package br.com.cactusdigital.erp.os.repository;

import br.com.cactusdigital.erp.os.entity.OsBaixaEstoque;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OsBaixaEstoqueRepository extends JpaRepository<OsBaixaEstoque, Long> {

    List<OsBaixaEstoque> findByOsAberturaId(Long osAberturaId);
}
