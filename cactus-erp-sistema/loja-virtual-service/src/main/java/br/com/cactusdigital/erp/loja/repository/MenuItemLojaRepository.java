package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.MenuItemLoja;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MenuItemLojaRepository extends JpaRepository<MenuItemLoja, Long> {

    List<MenuItemLoja> findByLojaIdOrderByPosicaoAscOrdemAscIdAsc(Long lojaId);
}
