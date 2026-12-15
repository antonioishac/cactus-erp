package br.com.cactusdigital.erp.fiscal.repository;

import br.com.cactusdigital.erp.fiscal.entity.CartaCorrecaoNfe;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoCartaCorrecao;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartaCorrecaoNfeRepository extends JpaRepository<CartaCorrecaoNfe, Long> {

    List<CartaCorrecaoNfe> findByNotaFiscalIdOrderByIdDesc(Long notaFiscalId);

    long countByNotaFiscalIdAndSituacao(Long notaFiscalId, SituacaoCartaCorrecao situacao);
}
