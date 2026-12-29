package br.com.cactusdigital.erp.agentes.repository;

import br.com.cactusdigital.erp.agentes.entity.AgenteConsumoModelo;
import java.util.List;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgenteConsumoModeloRepository extends JpaRepository<AgenteConsumoModelo, Long> {

    List<AgenteConsumoModelo> findByEmpresaIdAndMesReferenciaOrderByModelo(Long empresaId, String mesReferencia);

    /** Soma atômica; cria a linha do mês/modelo na primeira chamada. */
    @Transactional
    @Modifying
    @Query(value = "insert into agente_consumo_modelo (empresa_id, mes_referencia, modelo, tokens_entrada, tokens_saida, "
            + "data_criacao, data_atualizacao) values (:empresaId, :mes, :modelo, :entrada, :saida, utc_timestamp(6), utc_timestamp(6)) "
            + "on duplicate key update tokens_entrada = tokens_entrada + :entrada, tokens_saida = tokens_saida + :saida, "
            + "data_atualizacao = utc_timestamp(6)", nativeQuery = true)
    int somar(@Param("empresaId") Long empresaId, @Param("mes") String mes, @Param("modelo") String modelo,
            @Param("entrada") long entrada, @Param("saida") long saida);
}
