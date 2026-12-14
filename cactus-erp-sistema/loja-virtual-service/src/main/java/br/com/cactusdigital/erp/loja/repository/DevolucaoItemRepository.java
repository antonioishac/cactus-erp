package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.DevolucaoItem;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DevolucaoItemRepository extends JpaRepository<DevolucaoItem, Long> {

    List<DevolucaoItem> findByDevolucaoId(Long devolucaoId);
}
