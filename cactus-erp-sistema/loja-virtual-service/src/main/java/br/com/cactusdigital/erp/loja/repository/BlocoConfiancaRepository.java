package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.BlocoConfianca;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BlocoConfiancaRepository extends JpaRepository<BlocoConfianca, Long> {

    List<BlocoConfianca> findByLojaIdOrderByOrdemAscIdAsc(Long lojaId);

    void deleteByLojaId(Long lojaId);
}
