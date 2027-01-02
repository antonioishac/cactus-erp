package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.fiscal.AcbrMonitorClient;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ItemPedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.LojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalConsumidorResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.ModeloVendaOnline;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidor;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalConsumidorItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalConsumidorRepository;
import java.io.IOException;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ProdutoFiscalDTO;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import java.util.EnumSet;
import java.util.function.Consumer;
import org.hibernate.Hibernate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compõe e emite uma NFC-e a partir de um {@code Pedido} (loja-virtual-service) já
 * {@code PAGO} — ver Javadoc de {@link NotaFiscalConsumidor} pro desenho completo
 * (só Simples Nacional, com pagamento único pelo tPag da forma escolhida).
 */
@Service
@RequiredArgsConstructor
public class NotaFiscalConsumidorService {

    private final NotaFiscalConsumidorRepository repository;
    private final LojaVirtualClient lojaVirtualClient;
    private final CadastroClient cadastroClient;
    private final TravaSomenteHomologacao travaHomologacao;
    private final AcbrMonitorClient acbrMonitorClient;
    private final NfceIniBuilder iniBuilder;
    private final TributacaoNfceRegimeNormal tributacao;
    private final VigenciaPisCofins vigenciaPisCofins;
    private final FiscalMapper mapper;
    private final Transmissoes transmissoes;
    private final PoliticaNfeLoja politicaNfe;
    private final br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository nfeRepository;

    private static final Logger LOGGER = LoggerFactory.getLogger(NotaFiscalConsumidorService.class);
    private static final String CRT_REGIME_NORMAL = "3";
    private static final ZoneId FUSO_BRASILIA = ZoneId.of("America/Sao_Paulo");

    @Value("${cactus.acbr.host}")
    private String acbrHost;

    @Value("${cactus.acbr.porta}")
    private int acbrPorta;

    @Transactional(readOnly = true)
    public Page<NotaFiscalConsumidorResponse> listar(Pageable pageable) {
        Page<NotaFiscalConsumidor> pagina = repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, NotaFiscalConsumidor::getId, repository::buscarComItens, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public NotaFiscalConsumidorResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /**
     * Compõe a NFC-e (RASCUNHO) a partir do Pedido — busca pedido+loja (loja-virtual-service),
     * exige {@code lojaId} com {@code empresaId} vinculado e todo item com NCM/CSOSN
     * configurado (senão {@code ITEM_SEM_TRIBUTACAO_CONFIGURADA}). Reserva o próximo
     * número de NFC-e da série configurada. Não chama o ACBr Monitor ainda.
     */
    public NotaFiscalConsumidorResponse gerarDePedido(Long pedidoId) {
        if (repository.existsByPedidoId(pedidoId) || nfeRepository.existePedidoAtivo(pedidoId)) {
            throw new ConflictException(FiscalErrorCode.PEDIDO_JA_TEM_NOTA_CONSUMIDOR);
        }

        PedidoLojaClienteDTO pedido = lojaVirtualClient.buscarPedido(pedidoId);
        if (!"PAGO".equals(pedido.situacao())) {
            throw new BusinessException(FiscalErrorCode.PEDIDO_SITUACAO_INVALIDA_PARA_NOTA_CONSUMIDOR);
        }

        LojaClienteDTO loja = lojaVirtualClient.buscarLoja(pedido.lojaId());
        if (loja.empresaId() == null) {
            throw new BusinessException(FiscalErrorCode.LOJA_SEM_EMPRESA_VINCULADA);
        }

        EmpresaFiscalDTO emitenteLoja = cadastroClient.buscarEmpresa(loja.empresaId());
        if (politicaNfe.modelo(loja.empresaId(), pedido.lojaId(), emitenteLoja.uf(), pedido.ufEntrega()) == ModeloVendaOnline.NFE) {
            throw new BusinessException(FiscalErrorCode.NFE_PEDIDO_NAO_SUPORTADA,
                    "Este pedido sai em NF-e 55 (venda interestadual ou preferência da loja): use POST /api/v1/notas-fiscais/de-pedido/" + pedidoId);
        }
        boolean regimeNormal = CRT_REGIME_NORMAL.equals(emitenteLoja.crt());
        // Itens (e a tributação deles) são montados ANTES de reservar o número: dado faltante ou CST não suportado
        // recusa sem queimar numeração de NFC-e.
        List<NotaFiscalConsumidorItem> itens = regimeNormal ? montarItensRegimeNormal(pedido) : montarItensSimples(pedido);

        EmpresaConfiguracaoFiscalDTO configFiscal = cadastroClient.reservarProximoNumeroNfce(loja.empresaId());

        NotaFiscalConsumidor nota = NotaFiscalConsumidor.builder()
                .pedidoId(pedido.id())
                .lojaId(pedido.lojaId())
                .empresaId(loja.empresaId())
                .clienteLojaId(pedido.clienteLojaId())
                .serie(configFiscal.serieNfce())
                .numero(configFiscal.proximoNumeroNfce())
                .ambiente("PRODUCAO".equalsIgnoreCase(configFiscal.ambienteFiscal()) ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO)
                .valorTotal(pedido.valorTotal())
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();

        for (NotaFiscalConsumidorItem item : itens) {
            item.setNotaFiscalConsumidor(nota);
            nota.getItens().add(item);
        }

        return mapper.toResponse(repository.save(nota));
    }

    /** Monta o comando {@code NFE.CriarEnviarNFe} (via {@link NfceIniBuilder}) e chama o ACBr Monitor. Nunca invocado ao vivo nesta sessão. */
    public NotaFiscalConsumidorResponse emitir(Long id) {
        NotaFiscalConsumidor emitida = transmissoes.emitir(() -> {
            repository.buscarParaAtualizar(id);
            NotaFiscalConsumidor nota = buscarEntidade(id);
            Hibernate.initialize(nota.getItens());
            return nota;
        }, EnumSet.of(SituacaoNotaFiscal.RASCUNHO, SituacaoNotaFiscal.ERRO), repository::save, nota -> {
            travaHomologacao.verificarViaAcbr(cadastroClient.buscarConfiguracaoFiscal(nota.getEmpresaId()), nota.getAmbiente());
            EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(nota.getEmpresaId());
            PedidoLojaClienteDTO pedido = lojaVirtualClient.buscarPedido(nota.getPedidoId());
            if (CRT_REGIME_NORMAL.equals(emitente.crt())) {
                // rascunho composto em dezembro pode ser emitido em janeiro: alíquotas do ano da emissão
                calcularIbsCbs(nota.getItens(), LocalDate.ofInstant(nota.getDataEmissao(), FUSO_BRASILIA));
            }
            String comando = iniBuilder.construirComando(nota, emitente, pedido, 1);
            return () -> transmitir(comando);
        });
        return mapper.toResponse(emitida);
    }

    private Consumer<NotaFiscalConsumidor> transmitir(String comando) {
        try {
            String resposta = acbrMonitorClient.enviarComando(acbrHost, acbrPorta, comando);
            if (acbrMonitorClient.respostaComErro(resposta)) {
                return nota -> {
                    nota.setSituacao(SituacaoNotaFiscal.REJEITADA);
                    nota.setMensagemSefaz(truncar(resposta, 500));
                };
            }
            return nota -> {
                nota.setSituacao(SituacaoNotaFiscal.AUTORIZADA);
                nota.setChaveAcesso(extrair(resposta, "ChDFe", 44));
                nota.setProtocoloAutorizacao(extrair(resposta, "NProt", 30));
                nota.setMensagemSefaz(truncar("Autorizada.", 500));
            };
        } catch (IOException ex) {
            return nota -> {
                nota.setSituacao(SituacaoNotaFiscal.ERRO);
                nota.setMensagemSefaz(truncar("Falha de comunicação com o ACBr Monitor: " + ex.getMessage(), 500));
            };
        }
    }

    private List<NotaFiscalConsumidorItem> montarItensSimples(PedidoLojaClienteDTO pedido) {
        List<NotaFiscalConsumidorItem> itens = new ArrayList<>();
        int numeroItem = 1;
        for (ItemPedidoLojaClienteDTO itemPedido : pedido.itens()) {
            if (itemPedido.ncmSnapshot() == null || itemPedido.csosnSnapshot() == null) {
                throw new BusinessException(FiscalErrorCode.ITEM_SEM_TRIBUTACAO_CONFIGURADA);
            }
            itens.add(itemBase(itemPedido, numeroItem++).ncm(itemPedido.ncmSnapshot()).csosn(itemPedido.csosnSnapshot()).build());
        }
        return itens;
    }

    /**
     * Regime Normal: a tributação vem do cadastro do produto do ERP (snapshot {@code produtoErpIdSnapshot} do item do
     * pedido) — ICMS/PIS/COFINS obrigatórios; IBS/CBS quando o produto está classificado (sem dado = aviso, nunca bloqueio).
     */
    private List<NotaFiscalConsumidorItem> montarItensRegimeNormal(PedidoLojaClienteDTO pedido) {
        List<NotaFiscalConsumidorItem> itens = new ArrayList<>();
        Map<Long, ProdutoFiscalDTO> produtos = new HashMap<>();
        int numeroItem = 1;
        for (ItemPedidoLojaClienteDTO itemPedido : pedido.itens()) {
            if (itemPedido.produtoErpIdSnapshot() == null) {
                throw new BusinessException(FiscalErrorCode.ITEM_SEM_TRIBUTACAO_CONFIGURADA,
                        "Item '" + itemPedido.nomeSnapshot() + "' sem produto do ERP vinculado: a NFC-e do Regime Normal "
                                + "busca ICMS/PIS/COFINS no cadastro do produto");
            }
            ProdutoFiscalDTO produto = produtos.computeIfAbsent(itemPedido.produtoErpIdSnapshot(), cadastroClient::buscarProduto);
            String ncm = itemPedido.ncmSnapshot() != null ? itemPedido.ncmSnapshot() : produto.ncmCodigo();
            if (ncm == null) {
                throw new BusinessException(FiscalErrorCode.ITEM_SEM_TRIBUTACAO_CONFIGURADA,
                        "Produto #" + produto.id() + " sem NCM no cadastro nem na variante");
            }
            NotaFiscalConsumidorItem item = itemBase(itemPedido, numeroItem++).ncm(ncm).build();
            tributacao.aplicarTributosTradicionais(item, produto, vigenciaPisCofins.vigente(LocalDate.now(FUSO_BRASILIA)));
            classificarIbsCbs(item, produto);
            itens.add(item);
        }
        calcularIbsCbs(itens, LocalDate.now(FUSO_BRASILIA));
        return itens;
    }

    private static NotaFiscalConsumidorItem.NotaFiscalConsumidorItemBuilder<?, ?> itemBase(ItemPedidoLojaClienteDTO itemPedido, int numeroItem) {
        return NotaFiscalConsumidorItem.builder()
                .numeroItem(numeroItem)
                .varianteProdutoLojaId(itemPedido.varianteProdutoLojaId())
                .descricao(itemPedido.nomeSnapshot())
                .quantidade(itemPedido.quantidade())
                .valorUnitario(itemPedido.precoUnitario())
                .valorTotal(itemPedido.valorTotal());
    }

    /** Grava CST/cClassTrib do produto no item; sem classificação (ou que o ERP não emite) = aviso, o item sai sem IBS/CBS. */
    private void classificarIbsCbs(NotaFiscalConsumidorItem item, ProdutoFiscalDTO produto) {
        String codigo = produto.classificacaoIbsCbsPadrao();
        if (codigo == null || codigo.isBlank() || produto.cstIbsCbsPadrao() == null || produto.cstIbsCbsPadrao().isBlank()) {
            LOGGER.warn("NFC-e: item {} (produto #{}) sem CST/cClassTrib de IBS/CBS no cadastro; grupo IBS/CBS não gerado "
                    + "(obrigação legal desde 2026, a SEFAZ não rejeita a falta). Classifique o produto no ERP.", item.getNumeroItem(), produto.id());
            return;
        }
        ClassificacaoIbsCbsDTO classificacao = cadastroClient.buscarClassificacaoIbsCbs(codigo);
        if (!TributacaoNfceRegimeNormal.classificacaoEmitivel(classificacao)) {
            LOGGER.warn("NFC-e: item {} (produto #{}) com cClassTrib {} que a NFC-e ainda não emite ({}); grupo IBS/CBS não gerado.",
                    item.getNumeroItem(), produto.id(), codigo,
                    classificacao.motivoNaoSuportada() != null ? classificacao.motivoNaoSuportada() : "redução de alíquota");
            return;
        }
        item.setCstIbsCbs(classificacao.cst());
        item.setClassificacaoIbsCbs(classificacao.codigo());
    }

    /**
     * (Re)calcula o IBS/CBS dos itens classificados com as alíquotas do ano de {@code data}. Ano sem alíquota oficial
     * (2027+): o cadastro responde 422 e a emissão é recusada — nunca alíquota inventada (mesmo critério da NF-e).
     */
    private void calcularIbsCbs(List<NotaFiscalConsumidorItem> itens, LocalDate data) {
        Map<String, ClassificacaoIbsCbsDTO> classificacoes = new HashMap<>();
        AliquotaIbsCbsDTO aliquotas = null;
        for (NotaFiscalConsumidorItem item : itens) {
            if (item.getClassificacaoIbsCbs() == null) {
                continue;
            }
            ClassificacaoIbsCbsDTO classificacao = classificacoes.computeIfAbsent(item.getClassificacaoIbsCbs(), cadastroClient::buscarClassificacaoIbsCbs);
            if (classificacao.exigeGrupoTributacao() && aliquotas == null) {
                aliquotas = cadastroClient.buscarAliquotasIbsCbs(data);
            }
            tributacao.calcularIbsCbs(item, classificacao, aliquotas);
        }
    }

    private String truncar(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }

    private String extrair(String texto, String chave, int maxLength) {
        if (texto == null) {
            return null;
        }
        var matcher = java.util.regex.Pattern.compile("(?im)^\\s*" + chave + "\\s*=\\s*(.+?)\\s*$").matcher(texto);
        return matcher.find() ? truncar(matcher.group(1), maxLength) : null;
    }

    NotaFiscalConsumidor buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Nota fiscal de consumidor", id));
    }
}
