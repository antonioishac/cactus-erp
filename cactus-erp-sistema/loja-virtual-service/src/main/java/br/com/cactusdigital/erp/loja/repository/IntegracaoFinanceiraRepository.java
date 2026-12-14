package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.loja.entity.IntegracaoFinanceira;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.TipoIntegracaoFinanceira;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IntegracaoFinanceiraRepository extends JpaRepository<IntegracaoFinanceira, Long> {

    Optional<IntegracaoFinanceira> findByPedidoIdAndTipo(Long pedidoId, TipoIntegracaoFinanceira tipo);

    List<IntegracaoFinanceira> findTop200BySituacaoNotOrderByTentativasAscIdAsc(SituacaoIntegracao situacao);

    List<IntegracaoFinanceira> findTop50ByLojaIdAndSituacaoNotOrderByIdAsc(Long lojaId, SituacaoIntegracao situacao);

    long countByLojaIdAndSituacaoNot(Long lojaId, SituacaoIntegracao situacao);
}
