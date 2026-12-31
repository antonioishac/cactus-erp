package br.com.cactusdigital.erp.compras.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.compras.client.CadastroClient;
import br.com.cactusdigital.erp.compras.client.FiscalClient;
import br.com.cactusdigital.erp.compras.dto.DeParaResponse;
import br.com.cactusdigital.erp.compras.dto.ImportacaoNfeResponse;
import br.com.cactusdigital.erp.compras.dto.ImportacaoNfeResumoResponse;
import br.com.cactusdigital.erp.compras.dto.VincularItemNfeRequest;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfeDuplicata;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfeItem;
import br.com.cactusdigital.erp.compras.entity.ImportacaoNfeLote;
import br.com.cactusdigital.erp.compras.dto.LotesItemNfeRequest;
import br.com.cactusdigital.erp.compras.entity.OrigemImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.PedidoCompra;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.entity.VinculoProduto;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.repository.DeParaFornecedorProdutoRepository;
import br.com.cactusdigital.erp.compras.repository.ImportacaoNfeRepository;
import br.com.cactusdigital.erp.compras.repository.PedidoCompraRepository;
import br.com.cactusdigital.erp.compras.repository.RecebimentoCompraRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

/** Prévia e conferência da NF-e do fornecedor: nada entra no estoque aqui (ver {@link EntradaNfeService}). */
@Service
@RequiredArgsConstructor
public class ImportacaoNfeService {

    private final ImportacaoNfeRepository repository;
    private final DeParaFornecedorProdutoRepository deParaRepository;
    private final PedidoCompraRepository pedidoRepository;
    private final RecebimentoCompraRepository recebimentoRepository;
    private final NfeXmlParser parser;
    private final CadastroClient cadastroClient;
    private final FiscalClient fiscalClient;
    private final ConferenciaNfe conferencia;
    private final TransactionTemplate transacao;

    // as consultas ao cadastro e ao fiscal ficam fora de transação para não reter conexão

    public ImportacaoNfeResponse importar(Long empresaId, byte[] xml) {
        return importar(empresaId, xml, OrigemImportacaoNfe.UPLOAD, null);
    }

    public ImportacaoNfeResponse importarDoDfe(Long documentoId) {
        var documento = fiscalClient.buscarDocumento(documentoId);
        exigirNaoCancelada(documento.situacaoNfe());
        return importar(documento.empresaId(), fiscalClient.baixarXml(documentoId), OrigemImportacaoNfe.DFE, documentoId);
    }

    private ImportacaoNfeResponse importar(Long empresaId, byte[] xml, OrigemImportacaoNfe origem, Long documentoId) {
        NfeLida nfe = parser.ler(xml);
        if (!nfe.documentoDestinatario().equals(somenteDocumento(cadastroClient.buscarEmpresa(empresaId).cnpj()))) {
            throw new BusinessException(ComprasErrorCode.NFE_DESTINATARIO_DIVERGENTE);
        }
        exigirNaoCancelada(fiscalClient.situacaoPorChave(empresaId, nfe.chaveAcesso()).orElse(null));

        ImportacaoNfeResponse existente = transacao.execute(status -> pendenteDaChave(
                nfe.chaveAcesso(), repository.findByChaveAcesso(nfe.chaveAcesso()).orElse(null)));
        if (existente != null) {
            return existente;
        }
        String texto = new String(xml, StandardCharsets.UTF_8);
        ImportacaoNfe casada = ImportacaoNfe.builder().build();
        preencher(casada, nfe, empresaId, origem, documentoId, texto);
        vincular(casada);

        return transacao.execute(status -> {
            ImportacaoNfe importacao = repository.findByChaveAcesso(nfe.chaveAcesso()).orElse(null);
            ImportacaoNfeResponse concorrente = pendenteDaChave(nfe.chaveAcesso(), importacao);
            if (concorrente != null) {
                return concorrente;
            }
            if (importacao != null) {
                // estornada ou descartada: reaproveita o registro (a chave é única)
                importacao.getItens().clear();
                importacao.getDuplicatas().clear();
                repository.saveAndFlush(importacao);
            } else {
                importacao = ImportacaoNfe.builder().build();
            }
            preencher(importacao, nfe, empresaId, origem, documentoId, texto);
            importacao.setFornecedorId(casada.getFornecedorId());
            for (int i = 0; i < importacao.getItens().size(); i++) {
                copiarVinculo(casada.getItens().get(i), importacao.getItens().get(i));
            }
            return conferencia.montar(repository.saveAndFlush(importacao));
        });
    }

    /** A prévia já aberta para a chave; {@code null} se é para importar, erro se a nota já entrou. */
    private ImportacaoNfeResponse pendenteDaChave(String chave, ImportacaoNfe importacao) {
        if (importacao != null && importacao.getSituacao() == SituacaoImportacaoNfe.PENDENTE) {
            return conferencia.montar(importacao);
        }
        if ((importacao != null && importacao.getSituacao() == SituacaoImportacaoNfe.CONFIRMADA)
                || recebimentoRepository.existsByChaveAcessoNfe(chave)) {
            throw new ConflictException(ComprasErrorCode.NFE_JA_IMPORTADA);
        }
        return null;
    }

    /** Refaz o casamento automático (depois de cadastrar o fornecedor ou um produto). Vínculos manuais ficam. */
    public ImportacaoNfeResponse revincular(Long id) {
        ImportacaoNfe lida = transacao.execute(status -> {
            ImportacaoNfe importacao = pendenteParaAtualizar(id);
            Hibernate.initialize(importacao.getItens());
            return importacao;
        });
        vincular(lida);
        return transacao.execute(status -> {
            ImportacaoNfe importacao = pendenteParaAtualizar(id);
            importacao.setFornecedorId(lida.getFornecedorId());
            for (ImportacaoNfeItem item : importacao.getItens()) {
                // vínculo manual feito enquanto se consultava o cadastro prevalece
                if (item.getVinculo() != VinculoProduto.MANUAL) {
                    lida.getItens().stream().filter(i -> i.getId().equals(item.getId())).findFirst()
                            .ifPresent(i -> copiarVinculo(i, item));
                }
            }
            repository.flush();
            return conferencia.montar(importacao);
        });
    }

    public ImportacaoNfeResponse vincularItem(Long id, Long itemId, VincularItemNfeRequest request) {
        transacao.executeWithoutResult(status -> item(pendenteParaAtualizar(id), itemId));
        Long produtoId = cadastroClient.buscarProduto(request.produtoId()).id();
        return transacao.execute(status -> {
            ImportacaoNfe importacao = pendenteParaAtualizar(id);
            aplicar(item(importacao, itemId), produtoId, request.fatorConversao(), VinculoProduto.MANUAL);
            return conferencia.montar(importacao);
        });
    }

    private static ImportacaoNfeItem item(ImportacaoNfe importacao, Long itemId) {
        return importacao.getItens().stream().filter(i -> i.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> NotFoundException.of("Item da importação", itemId));
    }

    private static void copiarVinculo(ImportacaoNfeItem de, ImportacaoNfeItem para) {
        aplicar(para, de.getProdutoId(), de.getFatorConversao(), de.getVinculo());
    }

    /** Lotes digitados (ou corrigidos) na conferência, em quantidade na unidade da nota; lista vazia remove. */
    @Transactional
    public ImportacaoNfeResponse informarLotes(Long id, Long itemId, LotesItemNfeRequest request) {
        ImportacaoNfe importacao = pendenteParaAtualizar(id);
        ImportacaoNfeItem item = item(importacao, itemId);
        var lotes = request.lotes();
        BigDecimal soma = lotes.stream().map(LotesItemNfeRequest.Lote::quantidade).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (!lotes.isEmpty() && soma.compareTo(item.getQuantidade()) != 0) {
            throw new BusinessException(ComprasErrorCode.NFE_LOTE_INVALIDO,
                    "A soma dos lotes deve ser igual à quantidade da nota ("
                            + item.getQuantidade().stripTrailingZeros().toPlainString() + ")");
        }
        if (lotes.stream().map(l -> l.codigo().strip()).distinct().count() != lotes.size()) {
            throw new BusinessException(ComprasErrorCode.NFE_LOTE_INVALIDO, "Há lote repetido");
        }
        item.getLotes().clear();
        repository.flush();
        lotes.forEach(l -> item.getLotes().add(ImportacaoNfeLote.builder().item(item).codigo(l.codigo().strip())
                .quantidade(l.quantidade()).dataFabricacao(l.dataFabricacao()).dataValidade(l.dataValidade()).build()));
        repository.flush();
        return conferencia.montar(importacao);
    }

    @Transactional
    public ImportacaoNfeResponse vincularPedido(Long id, Long pedidoId) {
        ImportacaoNfe importacao = pendenteParaAtualizar(id);
        if (pedidoId != null) {
            PedidoCompra pedido = pedidoRepository.findById(pedidoId)
                    .orElseThrow(() -> NotFoundException.of("Pedido de compra", pedidoId));
            conferencia.exigirCompativel(importacao, pedido);
        }
        importacao.setPedidoId(pedidoId);
        return conferencia.montar(importacao);
    }

    @Transactional
    public void descartar(Long id) {
        pendenteParaAtualizar(id).setSituacao(SituacaoImportacaoNfe.DESCARTADA);
    }

    @Transactional(readOnly = true)
    public ImportacaoNfeResponse buscarPorId(Long id) {
        return conferencia.montar(repository.findById(id)
                .orElseThrow(() -> NotFoundException.of("Importação de NF-e", id)));
    }

    @Transactional(readOnly = true)
    public Page<ImportacaoNfeResumoResponse> listar(Long empresaId, SituacaoImportacaoNfe situacao, String busca,
            Pageable pageable) {
        return repository.filtrar(empresaId, situacao, StringUtils.hasText(busca) ? busca.trim() : null, pageable)
                .map(ImportacaoNfeResumoResponse::de);
    }

    @Transactional(readOnly = true)
    public Page<DeParaResponse> listarDePara(Long fornecedorId, Pageable pageable) {
        return (fornecedorId == null ? deParaRepository.findAll(pageable)
                : deParaRepository.findByFornecedorId(fornecedorId, pageable)).map(DeParaResponse::de);
    }

    @Transactional
    public void excluirDePara(Long id) {
        deParaRepository.delete(deParaRepository.findById(id)
                .orElseThrow(() -> NotFoundException.of("Vínculo fornecedor x produto", id)));
    }

    private void preencher(ImportacaoNfe i, NfeLida nfe, Long empresaId, OrigemImportacaoNfe origem, Long documentoId,
            String xml) {
        var e = nfe.emitente();
        i.setEmpresaId(empresaId);
        i.setChaveAcesso(nfe.chaveAcesso());
        i.setNumero(nfe.numero());
        i.setSerie(nfe.serie());
        i.setAmbiente(nfe.ambiente());
        i.setDataEmissao(nfe.dataEmissao());
        i.setEmitCnpj(e.documento());
        i.setEmitNome(e.nome());
        i.setEmitFantasia(e.fantasia());
        i.setEmitIe(e.ie());
        i.setEmitLogradouro(e.logradouro());
        i.setEmitNumero(e.numero());
        i.setEmitBairro(e.bairro());
        i.setEmitMunicipio(e.municipio());
        i.setEmitCodigoIbge(e.codigoIbge());
        i.setEmitUf(e.uf());
        i.setEmitCep(e.cep());
        i.setEmitFone(e.fone());
        i.setValorProdutos(nfe.valorProdutos());
        i.setValorTotal(nfe.valorTotal());
        i.setOrigem(origem);
        i.setDfeDocumentoId(documentoId);
        i.setSituacao(SituacaoImportacaoNfe.PENDENTE);
        i.setFornecedorId(null);
        i.setPedidoId(null);
        i.setRecebimentoId(null);
        i.setDataConfirmacao(null);
        i.setXml(xml);
        for (NfeLida.Item x : nfe.itens()) {
            ImportacaoNfeItem item = ImportacaoNfeItem.builder()
                    .importacao(i).numeroItem(x.numeroItem()).codigoFornecedor(x.codigoFornecedor()).gtin(x.gtin())
                    .gtinTributavel(x.gtinTributavel()).descricao(x.descricao()).ncm(x.ncm()).cest(x.cest())
                    .cfop(x.cfop()).unidade(x.unidade()).quantidade(x.quantidade()).valorUnitario(x.valorUnitario())
                    .unidadeTributavel(x.unidadeTributavel()).quantidadeTributavel(x.quantidadeTributavel())
                    .valorProduto(x.valorProduto()).valorDesconto(x.desconto()).valorFrete(x.frete())
                    .valorSeguro(x.seguro()).valorOutras(x.outras()).valorIpi(x.ipi()).valorIi(x.ii()).valorSt(x.st())
                    .fatorConversao(BigDecimal.ONE)
                    .build();
            for (NfeLida.Lote lote : x.lotes()) {
                item.getLotes().add(ImportacaoNfeLote.builder().item(item).codigo(lote.codigo())
                        .quantidade(lote.quantidade()).dataFabricacao(lote.fabricacao())
                        .dataValidade(lote.validade()).build());
            }
            i.getItens().add(item);
        }
        for (NfeLida.Duplicata d : nfe.duplicatas()) {
            i.getDuplicatas().add(ImportacaoNfeDuplicata.builder().importacao(i).numero(d.numero())
                    .dataVencimento(d.vencimento()).valor(d.valor()).build());
        }
    }

    private void vincular(ImportacaoNfe importacao) {
        importacao.setFornecedorId(cadastroClient.buscarFornecedorPorDocumento(importacao.getEmitCnpj())
                .map(CadastroClient.Fornecedor::id).orElse(null));
        for (ImportacaoNfeItem item : importacao.getItens()) {
            if (item.getVinculo() == VinculoProduto.MANUAL) {
                continue;
            }
            var dePara = importacao.getFornecedorId() == null ? null : deParaRepository
                    .findByFornecedorIdAndCodigoFornecedorAndUnidadeFornecedor(
                            importacao.getFornecedorId(), item.getCodigoFornecedor(), item.getUnidade())
                    .orElse(null);
            if (dePara != null) {
                aplicar(item, dePara.getProdutoId(), dePara.getFatorConversao(), VinculoProduto.DE_PARA);
                continue;
            }
            aplicar(item, null, BigDecimal.ONE, null);
            if (item.getGtin() != null) {
                cadastroClient.buscarProdutoPorGtin(item.getGtin())
                        .ifPresent(p -> aplicar(item, p.id(), p.fatorDoCodigo(item.getGtin()).orElse(BigDecimal.ONE),
                                VinculoProduto.GTIN));
            }
            // o GTIN da unidade tributável (ex.: a unidade dentro da caixa) traz o fator junto
            if (item.getProdutoId() == null && item.getGtinTributavel() != null
                    && !item.getGtinTributavel().equals(item.getGtin())
                    && item.getQuantidadeTributavel() != null && item.getQuantidadeTributavel().signum() > 0) {
                BigDecimal fator = item.getQuantidadeTributavel().divide(item.getQuantidade(), 6, RoundingMode.HALF_UP);
                if (fator.signum() > 0) {
                    cadastroClient.buscarProdutoPorGtin(item.getGtinTributavel())
                            .ifPresent(p -> aplicar(item, p.id(), fator.multiply(p.fatorDoCodigo(item.getGtinTributavel())
                                    .orElse(BigDecimal.ONE)).setScale(6, RoundingMode.HALF_UP), VinculoProduto.GTIN));
                }
            }
        }
    }

    private static void aplicar(ImportacaoNfeItem item, Long produtoId, BigDecimal fator, VinculoProduto vinculo) {
        item.setProdutoId(produtoId);
        item.setFatorConversao(fator);
        item.setVinculo(vinculo);
    }

    private ImportacaoNfe pendenteParaAtualizar(Long id) {
        ImportacaoNfe importacao = repository.buscarParaAtualizar(id)
                .orElseThrow(() -> NotFoundException.of("Importação de NF-e", id));
        if (importacao.getSituacao() != SituacaoImportacaoNfe.PENDENTE
                || PedidoCompraService.emProcessamento(importacao.getProcessandoDesde())) {
            throw new ConflictException(ComprasErrorCode.NFE_SITUACAO_INVALIDA);
        }
        return importacao;
    }

    static void exigirNaoCancelada(String situacaoNfe) {
        if ("CANCELADA".equals(situacaoNfe) || "DENEGADA".equals(situacaoNfe)) {
            throw new BusinessException(ComprasErrorCode.NFE_NAO_AUTORIZADA);
        }
    }

    private static String somenteDocumento(String documento) {
        return documento == null ? null : documento.replaceAll("[^0-9A-Za-z]", "");
    }
}
