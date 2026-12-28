package br.com.cactusdigital.erp.loja.repository;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.GrupoOpcao;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PdvOpcaoRepository extends Repository<GrupoOpcao, Long> {

    interface Vinculo {
        Long getProdutoErpId();

        Long getProdutoLojaId();
    }

    @Query("""
            select distinct v.produtoErpId as produtoErpId, p.id as produtoLojaId
              from VarianteProdutoLoja v join v.produtoLoja p, Loja l, GrupoOpcao g
             where l.id = p.lojaId and g.produtoLojaId = p.id and l.empresaId = :empresaId
               and v.produtoErpId is not null and v.situacao = :ativo and p.situacao = :ativo
             order by p.id""")
    List<Vinculo> vinculos(@Param("empresaId") Long empresaId, @Param("ativo") Situacao ativo);
}
