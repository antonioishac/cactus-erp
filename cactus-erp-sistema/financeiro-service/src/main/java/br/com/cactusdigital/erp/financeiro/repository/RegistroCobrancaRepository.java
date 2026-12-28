package br.com.cactusdigital.erp.financeiro.repository;

import br.com.cactusdigital.erp.financeiro.entity.RegistroCobranca;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroCobrancaRepository extends JpaRepository<RegistroCobranca, Long> {

    List<RegistroCobranca> findByEmpresaIdAndContaReceberIdInOrderByDataContatoDescIdDesc(Long empresaId, List<Long> contaReceberIds);

    List<RegistroCobranca> findByContaReceberIdOrderByDataContatoDescIdDesc(Long contaReceberId);
}
