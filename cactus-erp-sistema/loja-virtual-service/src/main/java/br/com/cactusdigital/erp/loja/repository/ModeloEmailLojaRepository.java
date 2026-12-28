package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.EventoNotificacao;
import br.com.cactusdigital.erp.loja.entity.ModeloEmailLoja;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ModeloEmailLojaRepository extends JpaRepository<ModeloEmailLoja, Long> {

    List<ModeloEmailLoja> findByLojaId(Long lojaId);

    Optional<ModeloEmailLoja> findByLojaIdAndEvento(Long lojaId, EventoNotificacao evento);
}
