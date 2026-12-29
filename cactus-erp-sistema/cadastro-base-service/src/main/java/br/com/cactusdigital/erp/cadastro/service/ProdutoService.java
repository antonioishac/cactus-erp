package br.com.cactusdigital.erp.cadastro.service;

import br.com.cactusdigital.erp.cadastro.dto.PrecoVendaRequest;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoImagemDTO;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoResponse;
import br.com.cactusdigital.erp.cadastro.dto.QualidadeProdutoRequest;
import br.com.cactusdigital.erp.cadastro.dto.RecalcularTributacaoPadraoRequest;
import br.com.cactusdigital.erp.common.domain.Situacao;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ProdutoService {

    Page<ProdutoResponse> listar(String nome, String codigoInterno, String gtin, Long produtoSubgrupoId,
            Long produtoMarcaId, Situacao situacao, Pageable pageable);

    /** {@code desde} = cursor de sincronização incremental, ver {@code ProdutoSpecifications}. */
    Page<ProdutoResponse> listar(String nome, String codigoInterno, String gtin, Long produtoSubgrupoId,
            Long produtoMarcaId, Situacao situacao, Instant desde, Pageable pageable);

    ProdutoResponse buscarPorId(Long id);

    ProdutoResponse criar(ProdutoRequest request);

    ProdutoResponse atualizar(Long id, ProdutoRequest request);

    void excluir(Long id);

    /** Produtos ativos sem foto (fila do agente de imagens), mais vendidos/antigos primeiro pela ordenação pedida. */
    Page<ProdutoResponse> listarSemImagem(Pageable pageable);

    /** Anexa uma foto; a primeira vira a principal. Carimba o produto para o PDV puxar a mudança. */
    ProdutoResponse adicionarImagem(Long id, ProdutoImagemDTO imagem);

    /** Remove a foto pela URL (desfazer do agente). Carimba o produto. */
    ProdutoResponse removerImagem(Long id, String url);

    /** Troca só o preço de venda e carimba o produto, para o PDV puxar a mudança pelo cursor de alteração. */
    ProdutoResponse atualizarPrecoVenda(Long id, PrecoVendaRequest request);

    /** Corrige só os campos informados (NCM, GTIN, nome, unidade, marca, subgrupo) e carimba o produto para o PDV. */
    ProdutoResponse atualizarPrecoCompra(Long id, br.com.cactusdigital.erp.cadastro.dto.PrecoCompraRequest request);

    ProdutoResponse corrigirQualidade(Long id, QualidadeProdutoRequest request);

    /** Resolve a tributação (grupo tributário do produto x operação x UF) e cacheia o resultado nos campos {@code *Padrao}. */
    ProdutoResponse recalcularTributacaoPadrao(Long id, RecalcularTributacaoPadraoRequest request);

    ProdutoResponse atualizarCusto(Long id, java.math.BigDecimal valorCusto, String origem);
}
