package br.com.cactusdigital.erp.financeiro.repository;

import br.com.cactusdigital.erp.financeiro.entity.ModalidadeRecebivel;
import br.com.cactusdigital.erp.financeiro.entity.TaxaAdquirencia;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TaxaAdquirenciaRepository extends JpaRepository<TaxaAdquirencia, Long>, JpaSpecificationExecutor<TaxaAdquirencia> {

    Optional<TaxaAdquirencia> findByEmpresaIdAndBandeiraAndModalidadeAndAtivoTrue(Long empresaId, String bandeira, ModalidadeRecebivel modalidade);

    boolean existsByEmpresaIdAndBandeiraAndModalidade(Long empresaId, String bandeira, ModalidadeRecebivel modalidade);

    boolean existsByEmpresaIdAndBandeiraAndModalidadeAndIdNot(Long empresaId, String bandeira, ModalidadeRecebivel modalidade, Long id);
}
