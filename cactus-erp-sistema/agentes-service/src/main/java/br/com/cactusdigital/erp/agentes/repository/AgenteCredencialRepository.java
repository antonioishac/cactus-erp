package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgenteCredencial;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AgenteCredencialRepository extends JpaRepository<AgenteCredencial, Long> {

    Optional<AgenteCredencial> findByEmpresaId(Long empresaId);

    Optional<AgenteCredencial> findByIdAndEmpresaId(Long id, Long empresaId);

    Optional<AgenteCredencial> findByEmpresaIdAndAtivaTrue(Long empresaId);

    /**
     * Soma atômica do consumo no mês (vira o contador do mês novo sozinho). No SET do MySQL a coluna do mês é a última,
     * para as anteriores ainda compararem com o valor antigo.
     */
    @Transactional
    @Modifying
    @Query(value = "update agente_credencial set "
            + "tokens_entrada_mes = case when mes_referencia = :mes then tokens_entrada_mes + :entrada else :entrada end, "
            + "tokens_saida_mes = case when mes_referencia = :mes then tokens_saida_mes + :saida else :saida end, "
            + "mes_referencia = :mes where id = :id", nativeQuery = true)
    int somarConsumo(@Param("id") Long id, @Param("mes") String mes, @Param("entrada") long entrada, @Param("saida") long saida);
}
