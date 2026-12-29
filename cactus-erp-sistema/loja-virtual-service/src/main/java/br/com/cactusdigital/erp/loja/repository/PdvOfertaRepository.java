package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.OfertaLoja;
import br.com.cactusdigital.erp.loja.entity.TipoOferta;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PdvOfertaRepository extends Repository<OfertaLoja, Long> {

    @Query("""
            select o from OfertaLoja o, Loja l
             where l.id = o.lojaId and l.empresaId = :empresaId and o.situacao = :ativo and o.tipo <> :fora
             order by o.id""")
    List<OfertaLoja> daFilial(@Param("empresaId") Long empresaId, @Param("ativo") Situacao ativo,
            @Param("fora") TipoOferta fora);
}
