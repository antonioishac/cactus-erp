package br.com.cactusdigital.erp.financeiro.repository;

import br.com.cactusdigital.erp.financeiro.entity.RecebivelCartao;
import br.com.cactusdigital.erp.financeiro.entity.SituacaoRecebivel;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RecebivelCartaoRepository extends JpaRepository<RecebivelCartao, Long>, JpaSpecificationExecutor<RecebivelCartao> {

    boolean existsByPdvDispositivoIdAndTefTransacaoIdAndParcela(String pdvDispositivoId, String tefTransacaoId, int parcela);

    List<RecebivelCartao> findByEmpresaIdAndVendaRegistroIdAndSituacaoNot(Long empresaId, Long vendaRegistroId, SituacaoRecebivel situacao);
}
