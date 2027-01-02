package br.com.cactusdigital.erp.fiscal.repository;

import br.com.cactusdigital.erp.fiscal.entity.DocumentoVendaOnline;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentoVendaOnlineRepository extends JpaRepository<DocumentoVendaOnline, Long> {

    List<DocumentoVendaOnline> findByEmpresaIdOrderByLojaIdAscUfDestinoAsc(Long empresaId);

    Optional<DocumentoVendaOnline> findByEmpresaIdAndLojaIdAndUfDestino(Long empresaId, Long lojaId, String ufDestino);
}
