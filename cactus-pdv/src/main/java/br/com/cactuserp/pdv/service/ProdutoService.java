package br.com.cactuserp.pdv.service;

import br.com.cactuserp.pdv.entity.Produto;
import br.com.cactuserp.pdv.repository.ProdutoCodigoBarrasRepository;
import br.com.cactuserp.pdv.repository.PesquisaProdutoRepository;
import br.com.cactuserp.pdv.repository.ProdutoRepository;
import br.com.cactuserp.pdv.repository.ProdutoUnidadeRepository;
import br.com.cactuserp.pdv.service.dto.PesquisarProdutoDTO;
import br.com.cactuserp.pdv.service.dto.ResultadoPesquisaProduto;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ProdutoService {

    private final ProdutoRepository produtoRepository;
    private final ProdutoUnidadeRepository produtoUnidadeRepository;
    private final PesquisaProdutoRepository pesquisaProdutoRepository;
    private final ProdutoCodigoBarrasRepository codigoBarrasRepository;

    /** Linhas máximas da tela de pesquisa (F11); acima disso a tela pede para refinar a busca. */
    public static final int LIMITE_PESQUISA = 50;

    public ProdutoService(ProdutoRepository produtoRepository,
                          ProdutoUnidadeRepository produtoUnidadeRepository,
                          PesquisaProdutoRepository pesquisaProdutoRepository,
                          ProdutoCodigoBarrasRepository codigoBarrasRepository) {
        this.produtoRepository = produtoRepository;
        this.produtoUnidadeRepository = produtoUnidadeRepository;
        this.pesquisaProdutoRepository = pesquisaProdutoRepository;
        this.codigoBarrasRepository = codigoBarrasRepository;
    }

    public List<Produto> listarTodos() {
        return produtoRepository.findAll();
    }

    public Optional<Produto> buscarPorCodigo(String codigo) {
        return buscarPorCodigoBarras(codigo).map(LeituraCodigo::produto);
    }

    /** GTIN principal (fator 1) e, senão, código de embalagem (vende {@code fator} unidades). */
    public Optional<LeituraCodigo> buscarPorCodigoBarras(String codigo) {
        Optional<Produto> principal = produtoRepository.findByGtin(codigo).filter(ProdutoService::vendavel);
        if (principal.isPresent()) {
            return principal.map(p -> new LeituraCodigo(p, BigDecimal.ONE));
        }
        return codigoBarrasRepository.findByCodigo(codigo).flatMap(c -> produtoRepository.findById(c.getProdutoId())
                .filter(ProdutoService::vendavel)
                .map(p -> new LeituraCodigo(p, c.getFator().stripTrailingZeros())));
    }

    public record LeituraCodigo(Produto produto, BigDecimal fator) {
        public boolean embalagem() {
            return fator.compareTo(BigDecimal.ONE) != 0;
        }
    }

    public Optional<Produto> buscarPorId(Long id) {
        return produtoRepository.findById(id);
    }

    public Optional<Produto> buscarPorCodigoBalanca(Integer codigo) {
        return produtoRepository.findByCodigoBalanca(codigo).filter(ProdutoService::vendavel);
    }

    public List<Produto> listarSemCodigoDeBarras(int limite) {
        return produtoRepository.listarSemCodigoDeBarras(PageRequest.of(0, limite));
    }

    public Map<Long, String> categoriasDe(List<Produto> produtos) {
        if (produtos.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> categorias = new HashMap<>();
        for (Object[] linha : produtoRepository.categoriasDe(produtos.stream().map(Produto::getId).toList())) {
            if (linha[1] != null) {
                categorias.put(((Number) linha[0]).longValue(), linha[1].toString());
            }
        }
        return categorias;
    }

    public List<Produto> buscarPorDescricao(String descricao) {
        return produtoRepository.buscarPorDescricao(descricao).stream().filter(ProdutoService::vendavel).toList();
    }

    /** Produto inativado no ERP ({@code SITUACAO = 'I'}) continua no banco (venda antiga o referencia), mas não se vende mais. */
    static boolean vendavel(Produto produto) {
        return !"I".equals(produto.getSituacao());
    }

    public Produto salvar(Produto produto) {
        return produtoRepository.save(produto);
    }

    public void deletar(Long id) {
        produtoRepository.deleteById(id);
    }

    public boolean existePorCodigo(String codigo) {
        return produtoRepository.existsByGtin(codigo);
    }

    /**
     * Monta a listagem da tela de pesquisa (F11, {@code PesquisaProdutoController})
     * — todo produto ativo se {@code filtroDescricao} vier vazio, ou filtrado
     * por descrição. <b>Ponto único</b> de resolução do "código de volta pro
     * PDV" (GTIN, senão código de balança) — antes essa lógica estava
     * duplicada e inconsistente entre a carga inicial e a busca em si, o que
     * fazia produtos vendidos por peso (sem GTIN) ficarem sem código
     * selecionável assim que o operador digitava algo pra filtrar.
     *
     * <p>Produto sem código nenhum (GTIN e balança nulos) continua na
     * lista com {@code codigo=null} — quem decide o que fazer com isso é
     * {@code PesquisaProdutoController}/{@code Pdv4Controller}: se
     * {@link PesquisarProdutoDTO#isVendidoPorPeso()}, dá pra selecionar
     * mesmo assim (pesa ao vivo, resolve pelo {@link PesquisarProdutoDTO#getId()}).
     */
    public List<PesquisarProdutoDTO> paraPesquisa(String filtroDescricao) {
        return pesquisar(filtroDescricao, LIMITE_PESQUISA).itens();
    }

    /**
     * Pesquisa limitada (projeção leve, uma query, índices — ver {@link PesquisaProdutoRepository}).
     * Pede {@code limite + 1} linhas só para saber se há mais ({@code truncado}).
     */
    public ResultadoPesquisaProduto pesquisar(String filtroDescricao, int limite) {
        List<PesquisarProdutoDTO> linhas = pesquisaProdutoRepository.pesquisar(filtroDescricao, limite + 1);
        boolean truncado = linhas.size() > limite;
        return new ResultadoPesquisaProduto(truncado ? List.copyOf(linhas.subList(0, limite)) : linhas, truncado);
    }

    /** Linhas máximas da tela de consulta de produto (F12). */
    public static final int LIMITE_CONSULTA = 50;

    /**
     * Consulta (F12): código exato (GTIN, depois balança) e, senão, busca limitada pelo mesmo caminho indexado da
     * pesquisa F11 ({@link PesquisaProdutoRepository}); só então carrega as entidades das linhas achadas em UMA
     * query ({@code findAllById}), preservando a ordem. Substitui o antigo {@code LIKE '%x%'} sem limite.
     */
    public ResultadoConsultaProduto consultar(String termo, int limite) {
        String t = termo == null ? "" : termo.trim();
        if (t.isEmpty()) return new ResultadoConsultaProduto(List.of(), false);
        Optional<Produto> exato = buscarPorCodigo(t);
        if (exato.isPresent()) return new ResultadoConsultaProduto(List.of(exato.get()), false);
        if (t.matches("\\d{1,9}")) {
            Optional<Produto> balanca = buscarPorCodigoBalanca(Integer.valueOf(t));
            if (balanca.isPresent()) return new ResultadoConsultaProduto(List.of(balanca.get()), false);
        }
        ResultadoPesquisaProduto achados = pesquisar(t, limite);
        List<Long> ids = achados.itens().stream().map(PesquisarProdutoDTO::id).toList();
        if (ids.isEmpty()) return new ResultadoConsultaProduto(List.of(), false);
        Map<Long, Produto> porId = new HashMap<>();
        for (Produto p : produtoRepository.findAllById(ids)) porId.put(p.getId(), p);
        List<Produto> ordenados = new ArrayList<>(ids.size());
        for (Long id : ids) {
            Produto p = porId.get(id);
            if (p != null) ordenados.add(p);
        }
        return new ResultadoConsultaProduto(ordenados, achados.truncado());
    }

    public record ResultadoConsultaProduto(List<Produto> itens, boolean truncado) {
    }
}
