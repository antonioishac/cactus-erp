package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.dto.ImportarProdutosRequest;
import br.com.cactusdigital.erp.loja.dto.ImportarProdutosResponse;
import br.com.cactusdigital.erp.loja.entity.ProdutoLoja;
import br.com.cactusdigital.erp.loja.dto.VinculoEmLoteResponse;
import org.springframework.util.StringUtils;
import java.util.ArrayList;
import java.util.List;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.client.ErpClient;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.SituacaoErpResponse;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.SituacaoIntegracao;
import br.com.cactusdigital.erp.loja.entity.VarianteProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.IntegracaoEstoqueRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.VarianteProdutoLojaRepository;
import java.util.Objects;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

/**
 * Configuração do modo canal. Vincular depósito e produto é só da plataforma: são dados do ERP que movimentam
 * estoque de uma empresa. O lojista apenas acompanha e pede a sincronização.
 */
@Service
@RequiredArgsConstructor
public class ModoCanalService {

    private final LojaRepository lojaRepository;
    private final VarianteProdutoLojaRepository varianteRepository;
    private final IntegracaoEstoqueRepository integracaoRepository;
    private final br.com.cactusdigital.erp.loja.repository.IntegracaoFinanceiraRepository financeiraRepository;
    private final ErpSincronizacaoService sincronizacao;
    private final ErpClient erp;
    private final br.com.cactusdigital.erp.loja.repository.CategoriaLojaRepository categoriaRepository;
    private final br.com.cactusdigital.erp.loja.repository.AtributoCategoriaRepository atributoRepository;
    private final br.com.cactusdigital.erp.loja.repository.ProdutoLojaRepository produtoRepository;
    private final LimitePlanoProdutos limitePlano;
    private final EscopoLoja escopo;
    private final BaixadorImagemExterna baixador;
    private final ImagemStorageService imagemStorage;
    private final br.com.cactusdigital.erp.loja.repository.ImagemProdutoLojaRepository imagemRepository;

    public void vincularDeposito(Long lojaId, Long depositoId) {
        escopo.exigirStaff();
        Loja loja = buscarLoja(lojaId);
        if (depositoId != null) {
            boolean daEmpresa = chamarErp(() -> erp.deposito(depositoId))
                    .filter(d -> loja.getEmpresaId() != null && Objects.equals(d.empresaId(), loja.getEmpresaId()))
                    .isPresent();
            if (!daEmpresa) {
                throw new BusinessException(LojaVirtualErrorCode.DEPOSITO_ERP_INVALIDO);
            }
        }
        loja.setDepositoErpId(depositoId);
        lojaRepository.save(loja);
    }

    public void vincularCliente(Long lojaId, Long clienteId) {
        escopo.exigirStaff();
        Loja loja = buscarLoja(lojaId);
        if (clienteId != null) {
            if (loja.getEmpresaId() == null || chamarErp(() -> erp.cliente(clienteId)).isEmpty()) {
                throw new BusinessException(LojaVirtualErrorCode.CLIENTE_ERP_INVALIDO);
            }
        }
        loja.setClienteErpId(clienteId);
        lojaRepository.save(loja);
    }

    public void vincularVenda(Long lojaId, br.com.cactusdigital.erp.loja.dto.VinculoVendaRequest request) {
        escopo.exigirStaff();
        Loja loja = buscarLoja(lojaId);
        loja.setVendaVendedorErpId(request.vendedorId());
        loja.setVendaCondicaoErpId(request.condicoesPagamentoId());
        loja.setVendaNotaTipoErpId(request.notaFiscalTipoId());
        loja.setVendaFormaErpId(request.formaPagamentoId());
        lojaRepository.save(loja);
    }

    public void vincularProduto(Long varianteId, Long produtoId) {
        escopo.exigirStaff();
        VarianteProdutoLoja variante = varianteRepository.findById(varianteId)
                .orElseThrow(() -> NotFoundException.of("VarianteProdutoLoja", varianteId));
        if (produtoId != null) {
            if (chamarErp(() -> erp.produto(produtoId)).isEmpty()) {
                throw NotFoundException.of("Produto do ERP", produtoId);
            }
            if (erp.inativoOuExcluido(produtoId)) {
                throw new BusinessException(br.com.cactusdigital.erp.common.exception.ErroComumCode.PRODUTO_INATIVO);
            }
            Long lojaId = varianteRepository.lojaDaVariante(varianteId);
            // duas variantes no mesmo produto publicariam o mesmo saldo duas vezes
            if (varianteRepository.existsByProdutoLoja_LojaIdAndProdutoErpIdAndIdNot(lojaId, produtoId, varianteId)) {
                throw new BusinessException(LojaVirtualErrorCode.PRODUTO_ERP_JA_VINCULADO);
            }
        }
        variante.setProdutoErpId(produtoId);
        varianteRepository.save(variante);
    }

    /**
     * Vincula as variantes ativas ainda soltas pelo GTIN e, sem ele, pelo SKU igual ao código interno. Só vincula
     * quando há exatamente um produto ativo no ERP e ele não está em outra variante da loja.
     */
    public VinculoEmLoteResponse vincularEmLote(Long lojaId, boolean previa) {
        escopo.exigirStaff();
        buscarLoja(lojaId);
        List<VinculoEmLoteResponse.Vinculo> vinculos = new ArrayList<>();
        java.util.Set<Long> usados = new java.util.HashSet<>();
        List<VinculoEmLoteResponse.SemVinculo> semVinculo = new ArrayList<>();
        for (VarianteProdutoLoja variante : varianteRepository.semVinculoNoErp(lojaId)) {
            List<ErpClient.Produto> achados = List.of();
            if (StringUtils.hasText(variante.getGtin())) {
                achados = chamarErp(() -> erp.produtosPorCodigo("gtin", variante.getGtin()));
            }
            if (achados.isEmpty()) {
                achados = chamarErp(() -> erp.produtosPorCodigo("codigoInterno", variante.getSku()));
            }
            String motivo = achados.isEmpty() ? "Nenhum produto ativo com este GTIN ou SKU"
                    : achados.size() > 1 ? "Mais de um produto no ERP com o mesmo código"
                    : usados.contains(achados.getFirst().id()) || varianteRepository.existsByProdutoLoja_LojaIdAndProdutoErpIdAndIdNot(
                            lojaId, achados.getFirst().id(), variante.getId()) ? "Produto do ERP já vinculado a outra variante"
                    : null;
            if (motivo != null) {
                semVinculo.add(new VinculoEmLoteResponse.SemVinculo(variante.getSku(), motivo));
                continue;
            }
            usados.add(achados.getFirst().id());
            vinculos.add(new VinculoEmLoteResponse.Vinculo(variante.getSku(), achados.getFirst().id()));
            if (!previa) {
                variante.setProdutoErpId(achados.getFirst().id());
                varianteRepository.save(variante);
            }
        }
        return new VinculoEmLoteResponse(previa ? 0 : vinculos.size(), semVinculo, vinculos);
    }

    /**
     * Cria produtos da loja a partir do ERP, já vinculados. Entram inativos para a loja completar foto e texto antes
     * de publicar; preço vem do ERP e o estoque chega na próxima sincronização.
     */
    public ImportarProdutosResponse importar(Long lojaId, ImportarProdutosRequest request) {
        escopo.exigirStaff();
        Loja lojaDestino = buscarLoja(lojaId);
        var categoria = categoriaRepository.findById(request.categoriaId())
                .filter(c -> c.getLojaId().equals(lojaId))
                .orElseThrow(() -> NotFoundException.of("Categoria", request.categoriaId()));
        if (atributoRepository.findByCategoriaLoja_IdOrderByOrdemAsc(categoria.getId()).stream()
                .anyMatch(a -> a.isObrigatorio() && a.isGeraVariacao())) {
            throw new BusinessException(LojaVirtualErrorCode.CATEGORIA_EXIGE_ATRIBUTOS);
        }
        int importados = 0;
        long vagas = limitePlano.vagas(lojaDestino);
        List<ImportarProdutosResponse.Ignorado> ignorados = new ArrayList<>();
        for (Long produtoId : request.produtoIds().stream().distinct().toList()) {
            String motivo = null;
            ErpClient.Produto produto = null;
            if (importados >= vagas) {
                motivo = "Limite de produtos do plano da loja";
            } else if (varianteRepository.existsByProdutoLoja_LojaIdAndProdutoErpIdAndIdNot(lojaId, produtoId, -1L)) {
                motivo = "Já está na loja";
            } else {
                produto = chamarErp(() -> erp.produto(produtoId)).orElse(null);
                if (produto == null) {
                    motivo = "Não encontrado no ERP";
                } else if (erp.inativoOuExcluido(produtoId)) {
                    motivo = "Inativo no ERP";
                } else if (produto.valorVenda() == null || produto.valorVenda().signum() <= 0) {
                    motivo = "Sem preço de venda no ERP";
                }
            }
            String sku = produto == null ? null
                    : StringUtils.hasText(produto.codigoInterno()) ? produto.codigoInterno() : "ERP-" + produtoId;
            if (motivo == null && varianteRepository.existsByProdutoLoja_LojaIdAndSku(lojaId, sku)) {
                motivo = "SKU " + sku + " já usado na loja";
            }
            if (motivo != null) {
                ignorados.add(new ImportarProdutosResponse.Ignorado(produtoId, motivo));
                continue;
            }
            ProdutoLoja novo = ProdutoLoja.builder()
                    .lojaId(lojaId).categoriaLoja(categoria).nome(cortar(produto.nome(), 150))
                    .descricao(cortar(produto.descricao(), 2000)).situacao(Situacao.INATIVO)
                    .build();
            // a cascata grava produto e variante juntos
            novo.getVariantes().add(VarianteProdutoLoja.builder()
                    .produtoLoja(novo).sku(sku).gtin(produto.gtin()).ncm(produto.ncmCodigo())
                    .precoVenda(produto.valorVenda()).produtoErpId(produtoId)
                    .build());
            produtoRepository.save(novo);
            copiarFotos(novo.getId(), produto.imagens());
            importados++;
        }
        return new ImportarProdutosResponse(importados, ignorados);
    }

    /** Fotos do ERP (URL) viram imagens da loja; a principal primeiro. Foto que falha é pulada, nunca a importação. */
    private void copiarFotos(Long produtoLojaId, List<ErpClient.Imagem> imagens) {
        if (imagens == null) {
            return;
        }
        var ordenadas = imagens.stream()
                .filter(i -> i.url() != null && !"INATIVO".equals(i.situacao()))
                .sorted(java.util.Comparator.comparing((ErpClient.Imagem i) -> !i.principal())
                        .thenComparing(i -> i.ordem() == null ? 0 : i.ordem()))
                .limit(ImagemProdutoService.MAXIMO_POR_PRODUTO).toList();
        int ordem = 0;
        for (ErpClient.Imagem imagem : ordenadas) {
            var bytes = baixador.baixar(imagem.url());
            if (bytes.isEmpty()) {
                continue;
            }
            try {
                FormatoImagem formato = FormatoImagem.detectar(bytes.get());
                byte[] processado = ProcessadorImagem.processar(bytes.get(), formato.contentType());
                String chave = java.util.UUID.randomUUID() + formato.extensao();
                imagemStorage.gravar(chave, processado);
                imagemStorage.apagarSeDesfizer(chave);
                imagemRepository.save(br.com.cactusdigital.erp.loja.entity.ImagemProdutoLoja.builder()
                        .produtoLojaId(produtoLojaId).chave(chave).contentType(formato.contentType()).ordem(ordem++).build());
            } catch (RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger(ModoCanalService.class)
                        .warn("Foto do ERP não aproveitada (produto da loja {}): {}", produtoLojaId, e.getMessage());
            }
        }
    }

    private static String cortar(String texto, int maximo) {
        return texto == null || texto.length() <= maximo ? texto : texto.substring(0, maximo);
    }

    public SituacaoErpResponse situacao(Long lojaId) {
        Loja loja = buscarLoja(lojaId);
        var estoque = integracaoRepository.findTop50ByLojaIdAndSituacaoNotOrderByIdAsc(lojaId, SituacaoIntegracao.ENVIADO).stream()
                .map(i -> new SituacaoErpResponse.Pendencia(i.getPedidoId(), i.getTipo().name(), i.getQuantidade(),
                        i.getSituacao(), i.getTentativas(), i.getUltimoErro()));
        var titulos = financeiraRepository.findTop50ByLojaIdAndSituacaoNotOrderByIdAsc(lojaId, SituacaoIntegracao.ENVIADO).stream()
                .map(i -> new SituacaoErpResponse.Pendencia(i.getPedidoId(),
                        switch (i.getTipo()) {
                            case LANCAR, REDUZIR -> "TITULO";
                            case BAIXAR -> "RECEBIMENTO";
                            case TAXA_ENTREGADOR -> "TAXA_ENTREGADOR";
                            case CANCELAR -> "CANCELAMENTO_TITULO";
                            case VENDA, REDUZIR_VENDA -> "VENDA";
                            case CANCELAR_VENDA -> "CANCELAMENTO_VENDA";
                        },
                        i.getValor(), i.getSituacao(), i.getTentativas(), i.getUltimoErro()));
        return new SituacaoErpResponse(
                loja.getDepositoErpId(),
                loja.getClienteErpId(),
                varianteRepository.idsVinculadosAoErp(lojaId).size(),
                integracaoRepository.countByLojaIdAndSituacaoNot(lojaId, SituacaoIntegracao.ENVIADO)
                        + financeiraRepository.countByLojaIdAndSituacaoNot(lojaId, SituacaoIntegracao.ENVIADO),
                java.util.stream.Stream.concat(estoque, titulos).toList(),
                loja.vinculoVenda());
    }

    public SituacaoErpResponse sincronizar(Long lojaId) {
        Loja loja = buscarLoja(lojaId);
        if (loja.getDepositoErpId() == null && loja.getClienteErpId() == null) {
            throw new BusinessException(LojaVirtualErrorCode.LOJA_SEM_MODO_CANAL);
        }
        sincronizacao.sincronizarLoja(lojaId, loja.getDepositoErpId());
        return situacao(lojaId);
    }

    private Loja buscarLoja(Long id) {
        escopo.exigir(id);
        return lojaRepository.findById(id).orElseThrow(() -> NotFoundException.of("Loja", id));
    }

    private <T> T chamarErp(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (RestClientException | org.springframework.security.oauth2.core.OAuth2AuthorizationException e) {
            throw new BusinessException(LojaVirtualErrorCode.ERP_INDISPONIVEL);
        }
    }
}
