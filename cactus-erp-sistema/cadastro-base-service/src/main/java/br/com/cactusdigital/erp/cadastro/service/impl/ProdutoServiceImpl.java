package br.com.cactusdigital.erp.cadastro.service.impl;

import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import org.springframework.security.core.context.SecurityContextHolder;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoFaixaPrecoDTO;
import br.com.cactusdigital.erp.cadastro.dto.PrecoVendaRequest;
import br.com.cactusdigital.erp.cadastro.dto.QualidadeProdutoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoImagemDTO;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoResponse;
import br.com.cactusdigital.erp.cadastro.dto.RecalcularTributacaoPadraoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ResolverTributacaoRequest;
import br.com.cactusdigital.erp.cadastro.dto.ResolverTributacaoResponse;
import br.com.cactusdigital.erp.cadastro.entity.Cest;
import br.com.cactusdigital.erp.cadastro.entity.GrupoTributario;
import br.com.cactusdigital.erp.cadastro.entity.Ncm;
import br.com.cactusdigital.erp.cadastro.entity.Produto;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoFaixaPreco;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoImagem;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoMarca;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoSubgrupo;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoTipo;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoUnidade;
import br.com.cactusdigital.erp.cadastro.mapper.ProdutoMapper;
import br.com.cactusdigital.erp.cadastro.dto.ProdutoCodigoBarrasDTO;
import br.com.cactusdigital.erp.cadastro.entity.ProdutoCodigoBarras;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import br.com.cactusdigital.erp.cadastro.repository.CestRepository;
import br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.cadastro.dto.IbsCbsResolvidoDTO;
import br.com.cactusdigital.erp.cadastro.repository.GrupoTributarioRepository;
import br.com.cactusdigital.erp.cadastro.repository.NcmRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoMarcaRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoSubgrupoRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoTipoRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoUnidadeRepository;
import br.com.cactusdigital.erp.cadastro.service.ProdutoService;
import br.com.cactusdigital.erp.cadastro.service.TributacaoResolucaoService;
import br.com.cactusdigital.erp.cadastro.specification.ProdutoSpecifications;
import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
class ProdutoServiceImpl implements ProdutoService {

    private final ProdutoRepository produtoRepository;
    private final ProdutoUnidadeRepository produtoUnidadeRepository;
    private final ProdutoMarcaRepository produtoMarcaRepository;
    private final ProdutoSubgrupoRepository produtoSubgrupoRepository;
    private final ProdutoTipoRepository produtoTipoRepository;
    private final NcmRepository ncmRepository;
    private final CestRepository cestRepository;
    private final GrupoTributarioRepository grupoTributarioRepository;
    private final TributacaoResolucaoService tributacaoResolucaoService;
    private final ProdutoMapper mapper;
    private final br.com.cactusdigital.erp.cadastro.service.HistoricoPrecoService historicoPrecoService;

    @Override
    @Transactional(readOnly = true)
    public Page<ProdutoResponse> listar(String nome, String codigoInterno, String gtin, Long produtoSubgrupoId,
            Long produtoMarcaId, Situacao situacao, Pageable pageable) {
        return listar(nome, codigoInterno, gtin, produtoSubgrupoId, produtoMarcaId, situacao, null, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProdutoResponse> listar(String nome, String codigoInterno, String gtin, Long produtoSubgrupoId,
            Long produtoMarcaId, Situacao situacao, Instant desde, Pageable pageable) {
        var specification = ProdutoSpecifications.comFiltros(nome, codigoInterno, gtin, produtoSubgrupoId, produtoMarcaId, situacao, desde);
        Page<Produto> pagina = produtoRepository.findAll(specification, pageable);
        hidratarColecoes(pagina);
        return pagina.map(mapper::toResponse);
    }

    /** Evita N+1 nas 2 coleções (`faixasPreco`/`imagens`) que {@link ProdutoResponse}
     * expõe — ver Javadoc de {@code ProdutoRepository#hidratarFaixasPreco}. */
    private void hidratarColecoes(Page<Produto> pagina) {
        if (pagina.isEmpty()) {
            return;
        }
        List<Long> ids = pagina.getContent().stream().map(Produto::getId).toList();
        produtoRepository.hidratarFaixasPreco(ids);
        produtoRepository.hidratarImagens(ids);
        produtoRepository.hidratarCodigosBarras(ids);
    }

    @Override
    @Transactional(readOnly = true)
    public ProdutoResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    @Override
    @Transactional
    public ProdutoResponse criar(ProdutoRequest request) {
        Produto produto = Produto.builder()
                .produtoUnidade(buscarUnidade(request.produtoUnidadeId()))
                .produtoMarca(request.produtoMarcaId() != null ? buscarMarca(request.produtoMarcaId()) : null)
                .produtoSubgrupo(buscarSubgrupo(request.produtoSubgrupoId()))
                .produtoTipo(request.produtoTipoId() != null ? buscarTipo(request.produtoTipoId()) : null)
                .gtin(request.gtin())
                .codigoInterno(request.codigoInterno())
                .nome(request.nome())
                .descricao(request.descricao())
                .descricaoPdv(request.descricaoPdv())
                .ncm(buscarNcm(request.ncmId()))
                .cest(request.cestId() != null ? buscarCest(request.cestId()) : null)
                .grupoTributario(buscarGrupoTributario(request.grupoTributarioId()))
                .tipoItemSped(request.tipoItemSped())
                .iat(request.iat())
                .ippt(request.ippt())
                .exigeVerificacaoIdade(Boolean.TRUE.equals(request.exigeVerificacaoIdade()))
                .controlaLote(Boolean.TRUE.equals(request.controlaLote()))
                .controlaValidade(Boolean.TRUE.equals(request.controlaValidade()))
                .controlaSerie(Boolean.TRUE.equals(request.controlaSerie()))
                .totalizadorParcial(request.totalizadorParcial())
                .codigoBalanca(request.codigoBalanca())
                .pafPSt(request.pafPSt())
                .valorCusto(request.valorCusto())
                .valorCompra(request.valorCompra())
                .valorVenda(request.valorVenda())
                .estoqueMinimo(request.estoqueMinimo())
                .estoqueMaximo(request.estoqueMaximo())
                .situacao(request.situacao())
                .build();

        aplicarFaixasPreco(produto, request.faixasPreco());
        aplicarImagens(produto, request.imagens());
        aplicarCodigosBarras(produto, request.codigosBarras());

        return mapper.toResponse(produtoRepository.save(produto));
    }

    @Override
    @Transactional
    public ProdutoResponse atualizar(Long id, ProdutoRequest request) {
        Produto produto = buscarEntidade(id);
        produto.setProdutoUnidade(buscarUnidade(request.produtoUnidadeId()));
        produto.setProdutoMarca(request.produtoMarcaId() != null ? buscarMarca(request.produtoMarcaId()) : null);
        produto.setProdutoSubgrupo(buscarSubgrupo(request.produtoSubgrupoId()));
        produto.setProdutoTipo(request.produtoTipoId() != null ? buscarTipo(request.produtoTipoId()) : null);
        produto.setGtin(request.gtin());
        produto.setCodigoInterno(request.codigoInterno());
        produto.setNome(request.nome());
        produto.setDescricao(request.descricao());
        produto.setDescricaoPdv(request.descricaoPdv());
        produto.setNcm(buscarNcm(request.ncmId()));
        produto.setCest(request.cestId() != null ? buscarCest(request.cestId()) : null);
        produto.setGrupoTributario(buscarGrupoTributario(request.grupoTributarioId()));
        produto.setTipoItemSped(request.tipoItemSped());
        produto.setIat(request.iat());
        produto.setIppt(request.ippt());
        produto.setExigeVerificacaoIdade(Boolean.TRUE.equals(request.exigeVerificacaoIdade()));
        if (request.controlaLote() != null) {
            produto.setControlaLote(request.controlaLote());
        }
        if (request.controlaValidade() != null) {
            produto.setControlaValidade(request.controlaValidade());
        }
        if (request.controlaSerie() != null) {
            produto.setControlaSerie(request.controlaSerie());
        }
        produto.setTotalizadorParcial(request.totalizadorParcial());
        produto.setCodigoBalanca(request.codigoBalanca());
        produto.setPafPSt(request.pafPSt());
        // quem não vê o custo recebe nulo na leitura: preserva o gravado em vez de apagar
        if (PermissaoCusto.podeVer(SecurityContextHolder.getContext().getAuthentication())) {
            historicoPrecoService.registrar(produto.getId(), produto.getValorCusto(), request.valorCusto(), "CUSTO_CADASTRO");
            produto.setValorCusto(request.valorCusto());
            produto.setValorCompra(request.valorCompra());
        }
        historicoPrecoService.registrar(produto.getId(), produto.getValorVenda(), request.valorVenda(), "CADASTRO");
        produto.setValorVenda(request.valorVenda());
        produto.setEstoqueMinimo(request.estoqueMinimo());
        produto.setEstoqueMaximo(request.estoqueMaximo());
        produto.setSituacao(request.situacao());

        aplicarFaixasPreco(produto, request.faixasPreco());
        aplicarImagens(produto, request.imagens());
        aplicarCodigosBarras(produto, request.codigosBarras());
        // Faixas e imagens são coleções inversas: mexer só nelas não "suja" o produto e o carimbo não andaria — o pull
        // incremental do PDV (cursor = dataAtualizacao) nunca veria a mudança.
        produto.setDataAtualizacao(Instant.now());

        return mapper.toResponse(produto);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProdutoResponse> listarSemImagem(Pageable pageable) {
        Page<Produto> pagina = produtoRepository.findAll(ProdutoSpecifications.ativosSemImagem(), pageable);
        hidratarColecoes(pagina);
        return pagina.map(mapper::toResponse);
    }

    @Override
    @Transactional
    public ProdutoResponse adicionarImagem(Long id, ProdutoImagemDTO dto) {
        Produto produto = buscarEntidade(id);
        ProdutoImagem imagem = mapper.toEntity(dto);
        imagem.setProduto(produto);
        boolean primeira = produto.getImagens().isEmpty();
        imagem.setPrincipal(primeira || dto.principal());
        if (imagem.isPrincipal()) {
            produto.getImagens().forEach(existente -> existente.setPrincipal(false));
        }
        produto.getImagens().add(imagem);
        produto.setDataAtualizacao(Instant.now());
        return mapper.toResponse(produto);
    }

    @Override
    @Transactional
    public ProdutoResponse atualizarPrecoVenda(Long id, PrecoVendaRequest request) {
        Produto produto = buscarEntidade(id);
        historicoPrecoService.registrar(produto.getId(), produto.getValorVenda(), request.valorVenda(), "PRECO");
        produto.setValorVenda(request.valorVenda());
        produto.setDataAtualizacao(Instant.now());
        return mapper.toResponse(produto);
    }

    @Override
    @Transactional
    public ProdutoResponse atualizarPrecoCompra(Long id, br.com.cactusdigital.erp.cadastro.dto.PrecoCompraRequest request) {
        Produto produto = buscarEntidade(id);
        produto.setValorCompra(request.valorCompra());
        historicoPrecoService.registrar(produto.getId(), produto.getValorCusto(), request.valorCusto(), "CUSTO_COMPRA");
        produto.setValorCusto(request.valorCusto());
        produto.setDataAtualizacao(Instant.now());
        return mapper.toResponse(produto);
    }

    @Override
    @Transactional
    public ProdutoResponse atualizarCusto(Long id, java.math.BigDecimal valorCusto, String origem) {
        Produto produto = buscarEntidade(id);
        historicoPrecoService.registrar(produto.getId(), produto.getValorCusto(), valorCusto, origem);
        produto.setValorCusto(valorCusto);
        produto.setDataAtualizacao(Instant.now());
        return mapper.toResponse(produto);
    }

    @Override
    @Transactional
    public ProdutoResponse corrigirQualidade(Long id, QualidadeProdutoRequest request) {
        Produto produto = buscarEntidade(id);
        if (request.ncmId() != null) {
            produto.setNcm(buscarNcm(request.ncmId()));
        }
        if (request.gtin() != null) {
            validarGtinLivre(produto, request.gtin());
            produto.setGtin(request.gtin());
        }
        if (request.nome() != null) {
            produto.setNome(request.nome());
        }
        if (request.produtoUnidadeId() != null) {
            produto.setProdutoUnidade(buscarUnidade(request.produtoUnidadeId()));
        }
        if (request.produtoMarcaId() != null) {
            produto.setProdutoMarca(buscarMarca(request.produtoMarcaId()));
        }
        if (request.produtoSubgrupoId() != null) {
            produto.setProdutoSubgrupo(buscarSubgrupo(request.produtoSubgrupoId()));
        }
        produto.setDataAtualizacao(Instant.now());
        return mapper.toResponse(produto);
    }

    @Override
    @Transactional
    public ProdutoResponse removerImagem(Long id, String url) {
        Produto produto = buscarEntidade(id);
        boolean removeu = produto.getImagens().removeIf(imagem -> imagem.getUrl().equals(url));
        if (!removeu) {
            throw NotFoundException.of("Imagem do produto", id);
        }
        if (!produto.getImagens().isEmpty() && produto.getImagens().stream().noneMatch(ProdutoImagem::isPrincipal)) {
            produto.getImagens().get(0).setPrincipal(true);
        }
        produto.setDataAtualizacao(Instant.now());
        return mapper.toResponse(produto);
    }

    @Override
    @Transactional
    public void excluir(Long id) {
        produtoRepository.delete(buscarEntidade(id));
    }

    @Override
    @Transactional
    public ProdutoResponse recalcularTributacaoPadrao(Long id, RecalcularTributacaoPadraoRequest request) {
        Produto produto = buscarEntidade(id);

        ResolverTributacaoResponse resolvido = tributacaoResolucaoService.resolver(new ResolverTributacaoRequest(
                produto.getGrupoTributario().getId(), request.operacaoFiscalId(), request.ufDestino()));
        IbsCbsResolvidoDTO ibsCbs = resolvido.ibsCbs();
        // O padrão do produto é o que a NFC-e (PDV e loja) usa: classificação que a tabela oficial não aceita em NFC-e não entra.
        if (ibsCbs != null && !ibsCbs.aceitaNfce()) {
            throw new BusinessException(CadastroErrorCode.CLASSIFICACAO_IBS_CBS_NAO_ACEITA_NFCE, "cClassTrib "
                    + ibsCbs.classificacaoTributaria() + " não é aceito em NFC-e; recalcule com a operação de venda ao consumidor "
                    + "ou ajuste a configuração tributária");
        }

        produto.setCstIcmsPadrao(resolvido.icms() != null ? resolvido.icms().cstIcms() : null);
        produto.setCsosnPadrao(resolvido.icms() != null ? resolvido.icms().csosn() : null);
        produto.setAliquotaIcmsPadrao(resolvido.icms() != null ? resolvido.icms().aliquota() : null);
        produto.setAliquotaIpiPadrao(resolvido.ipi() != null ? resolvido.ipi().aliquotaPercentual() : null);
        produto.setAliquotaPisPadrao(resolvido.pis() != null ? resolvido.pis().aliquotaPercentual() : null);
        produto.setAliquotaCofinsPadrao(resolvido.cofins() != null ? resolvido.cofins().aliquotaPercentual() : null);
        produto.setAliquotaIssqnPadrao(resolvido.iss() != null ? resolvido.iss().aliquotaPercentual() : null);
        produto.setCstIbsCbsPadrao(ibsCbs != null ? ibsCbs.cst() : null);
        produto.setClassificacaoIbsCbsPadrao(ibsCbs != null ? ibsCbs.classificacaoTributaria() : null);
        boolean comReducao = ibsCbs != null && ibsCbs.reducaoAliquota();
        produto.setPercentualReducaoIbsPadrao(comReducao ? ibsCbs.percentualReducaoIbs() : null);
        produto.setPercentualReducaoCbsPadrao(comReducao ? ibsCbs.percentualReducaoCbs() : null);
        produto.setDataResolucaoPadrao(Instant.now());

        return mapper.toResponse(produto);
    }

    /** O GTIN principal não pode ser o código de embalagem de ninguém (a leitura ficaria ambígua). */
    private void validarGtinLivre(Produto produto, String gtin) {
        if (gtin == null || gtin.isBlank()) {
            return;
        }
        boolean repetidoNoProduto = produto.getCodigosBarras().stream().anyMatch(c -> c.getCodigo().equals(gtin));
        if (repetidoNoProduto || !produtoRepository.codigosDeEmbalagemEmUso(List.of(gtin), produto.getId()).isEmpty()) {
            throw new ConflictException(CadastroErrorCode.CODIGO_BARRAS_EM_USO, "Código de barras " + gtin + " já está em uso");
        }
    }

    /**
     * Mescla por código (e não "clear e reconstrói"): o Hibernate insere antes de excluir e estouraria o índice único.
     * Lista nula mantém o que já existe.
     */
    private void aplicarCodigosBarras(Produto produto, List<ProdutoCodigoBarrasDTO> pedidos) {
        if (pedidos == null) {
            validarGtinLivre(produto, produto.getGtin());
            return;
        }
        var novos = new LinkedHashMap<String, ProdutoCodigoBarrasDTO>();
        for (ProdutoCodigoBarrasDTO dto : pedidos) {
            if (novos.put(dto.codigo(), dto) != null || dto.codigo().equals(produto.getGtin())) {
                throw new ConflictException(CadastroErrorCode.CODIGO_BARRAS_EM_USO,
                        "Código de barras " + dto.codigo() + " repetido no próprio produto");
            }
        }
        if (!novos.isEmpty()) {
            var emUso = new ArrayList<>(produtoRepository.codigosDeEmbalagemEmUso(novos.keySet(), produto.getId()));
            emUso.addAll(produtoRepository.gtinsPrincipaisEmUso(novos.keySet(), produto.getId()));
            if (!emUso.isEmpty()) {
                throw new ConflictException(CadastroErrorCode.CODIGO_BARRAS_EM_USO,
                        "Código de barras já usado por outro produto: " + String.join(", ", emUso));
            }
        }
        produto.getCodigosBarras().removeIf(c -> !novos.containsKey(c.getCodigo()));
        produto.getCodigosBarras().forEach(c -> {
            ProdutoCodigoBarrasDTO dto = novos.remove(c.getCodigo());
            c.setFator(dto.fator());
            c.setDescricao(dto.descricao());
        });
        novos.values().forEach(dto -> produto.getCodigosBarras().add(ProdutoCodigoBarras.builder()
                .produto(produto).codigo(dto.codigo()).fator(dto.fator()).descricao(dto.descricao()).build()));
        validarGtinLivre(produto, produto.getGtin());
    }

    /** Mesmo padrão "clear e reconstrói" do {@link br.com.cactusdigital.erp.cadastro.service.PessoaAssembler}. */
    private void aplicarFaixasPreco(Produto produto, List<ProdutoFaixaPrecoDTO> faixasPreco) {
        validarFaixasPreco(produto, faixasPreco);
        produto.getFaixasPreco().clear();
        for (ProdutoFaixaPrecoDTO dto : faixasPreco != null ? faixasPreco : List.<ProdutoFaixaPrecoDTO>of()) {
            ProdutoFaixaPreco faixa = mapper.toEntity(dto);
            faixa.setProduto(produto);
            produto.getFaixasPreco().add(faixa);
        }
    }

    /**
     * Regras que o PDV pressupõe ao recalcular o preço pela quantidade (usa a maior faixa que cabe): vigência coerente,
     * nenhuma faixa ativa repetida na mesma quantidade com vigências que se cruzam, e nenhuma faixa mais cara que o varejo.
     */
    static void validarFaixasPreco(Produto produto, List<ProdutoFaixaPrecoDTO> faixas) {
        if (faixas == null) {
            return;
        }
        var ativas = new java.util.ArrayList<ProdutoFaixaPrecoDTO>();
        for (ProdutoFaixaPrecoDTO f : faixas) {
            if (f.dataInicio() != null && f.dataFim() != null && f.dataFim().isBefore(f.dataInicio())) {
                throw new br.com.cactusdigital.erp.common.exception.BusinessException(
                        br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode.FAIXA_PRECO_VIGENCIA_INVALIDA);
            }
            if (f.situacao() == br.com.cactusdigital.erp.common.domain.Situacao.INATIVO) {
                continue;
            }
            if (produto.getValorVenda() != null && f.valorUnitario().compareTo(produto.getValorVenda()) > 0) {
                throw new br.com.cactusdigital.erp.common.exception.BusinessException(
                        br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode.FAIXA_PRECO_ACIMA_DO_VAREJO);
            }
            ativas.add(f);
        }
        for (int i = 0; i < ativas.size(); i++) {
            for (int j = i + 1; j < ativas.size(); j++) {
                var a = ativas.get(i);
                var b = ativas.get(j);
                if (a.quantidadeMinima().compareTo(b.quantidadeMinima()) == 0 && vigenciasSeCruzam(a, b)) {
                    throw new br.com.cactusdigital.erp.common.exception.BusinessException(
                            br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode.FAIXA_PRECO_DUPLICADA);
                }
            }
        }
    }

    private static boolean vigenciasSeCruzam(ProdutoFaixaPrecoDTO a, ProdutoFaixaPrecoDTO b) {
        boolean aTerminaAntes = a.dataFim() != null && b.dataInicio() != null && a.dataFim().isBefore(b.dataInicio());
        boolean bTerminaAntes = b.dataFim() != null && a.dataInicio() != null && b.dataFim().isBefore(a.dataInicio());
        return !aTerminaAntes && !bTerminaAntes;
    }

    private void aplicarImagens(Produto produto, List<ProdutoImagemDTO> imagens) {
        produto.getImagens().clear();
        for (ProdutoImagemDTO dto : imagens != null ? imagens : List.<ProdutoImagemDTO>of()) {
            ProdutoImagem imagem = mapper.toEntity(dto);
            imagem.setProduto(produto);
            produto.getImagens().add(imagem);
        }
    }

    private Produto buscarEntidade(Long id) {
        return produtoRepository.findById(id).orElseThrow(() -> NotFoundException.of("Produto", id));
    }

    private ProdutoUnidade buscarUnidade(Long id) {
        return produtoUnidadeRepository.findById(id).orElseThrow(() -> NotFoundException.of("Unidade de produto", id));
    }

    private ProdutoMarca buscarMarca(Long id) {
        return produtoMarcaRepository.findById(id).orElseThrow(() -> NotFoundException.of("Marca de produto", id));
    }

    private ProdutoSubgrupo buscarSubgrupo(Long id) {
        return produtoSubgrupoRepository.findById(id).orElseThrow(() -> NotFoundException.of("Subgrupo de produto", id));
    }

    private ProdutoTipo buscarTipo(Long id) {
        return produtoTipoRepository.findById(id).orElseThrow(() -> NotFoundException.of("Tipo de produto", id));
    }

    private Ncm buscarNcm(Long id) {
        return ncmRepository.findById(id).orElseThrow(() -> NotFoundException.of("NCM", id));
    }

    private Cest buscarCest(Long id) {
        return cestRepository.findById(id).orElseThrow(() -> NotFoundException.of("CEST", id));
    }

    private GrupoTributario buscarGrupoTributario(Long id) {
        return grupoTributarioRepository.findById(id).orElseThrow(() -> NotFoundException.of("Grupo tributário", id));
    }
}
