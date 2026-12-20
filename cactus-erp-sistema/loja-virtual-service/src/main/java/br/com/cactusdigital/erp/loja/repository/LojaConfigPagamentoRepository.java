package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.LojaConfigPagamento;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LojaConfigPagamentoRepository extends JpaRepository<LojaConfigPagamento, Long> {

    Optional<LojaConfigPagamento> findByLojaId(Long lojaId);
}
