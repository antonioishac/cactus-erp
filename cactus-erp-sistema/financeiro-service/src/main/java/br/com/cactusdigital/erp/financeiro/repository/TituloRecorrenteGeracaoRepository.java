package br.com.cactusdigital.erp.financeiro.repository;

import br.com.cactusdigital.erp.financeiro.entity.TituloRecorrenteGeracao;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TituloRecorrenteGeracaoRepository extends JpaRepository<TituloRecorrenteGeracao, Long> {

    boolean existsByRecorrenteIdAndCompetencia(Long recorrenteId, LocalDate competencia);
}
