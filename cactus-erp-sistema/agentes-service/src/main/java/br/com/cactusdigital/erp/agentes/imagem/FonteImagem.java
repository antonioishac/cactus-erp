package br.com.cactusdigital.erp.agentes.imagem;

import br.com.cactusdigital.erp.agentes.cliente.ProdutoCadastro;
import java.util.List;

/** Origem de fotos de produto com licença conhecida. Sem raspagem de site: só APIs/bases abertas ou contratadas. */
public interface FonteImagem {

    String nome();

    /** Fotos para um produto: por GTIN quando válido; algumas fontes também por nome. */
    List<CandidataImagem> buscar(ProdutoCadastro produto);
}
