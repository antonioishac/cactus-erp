package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ItemPedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.LojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.ProdutoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaItemClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalConsumidorRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * NF-e 55 da venda online <b>interestadual</b> (NFC-e só vale dentro da UF). Atrás de
 * {@code cactus.fiscal.loja.nfe-interestadual} (desligada: decisão do contador pendente). O pedido da loja não tem
 * código IBGE do município, informado por quem emite, nem inscrição estadual: o destinatário é sempre pessoa física
 * não contribuinte. Frete e desconto do pedido são rateados pelos itens.
 */
@Service
@RequiredArgsConstructor
public class NotaFiscalPedidoService {

    private static final ZoneId FUSO_BRASILIA = ZoneId.of("America/Sao_Paulo");

    private final NotaFiscalEletronicaRepository repository;
    private final NotaFiscalConsumidorRepository nfceRepository;
    private final LojaVirtualClient lojaVirtualClient;
    private final CadastroClient cadastroClient;
    private final DestinatarioNfe destinatarioNfe;
    private final NotaFiscalEletronicaService notaService;
    private final CalculadoraIbsCbs calculadoraIbsCbs;
    private final SimplesNacionalIbsCbs simplesNacional;
    private final PoliticaNfeLoja politica;
    private final FiscalMapper mapper;

    public NotaFiscalEletronicaResponse gerarDePedido(Long pedidoId, Integer codigoIbgeMunicipio) {
        if (!politica.nfeInterestadual()) {
            throw recusa("NF-e de venda online está desligada (cactus.fiscal.loja.nfe-interestadual)");
        }
        if (nfceRepository.existsByPedidoId(pedidoId) || repository.existePedidoAtivo(pedidoId)) {
            throw new ConflictException(FiscalErrorCode.PEDIDO_JA_TEM_NOTA_CONSUMIDOR, "Este pedido já tem documento fiscal");
        }
        PedidoLojaClienteDTO pedido = lojaVirtualClient.buscarPedido(pedidoId);
        if (!"PAGO".equals(pedido.situacao())) {
            throw new BusinessException(FiscalErrorCode.PEDIDO_SITUACAO_INVALIDA_PARA_NOTA_CONSUMIDOR);
        }
        LojaClienteDTO loja = lojaVirtualClient.buscarLoja(pedido.lojaId());
        if (loja.empresaId() == null) {
            throw new BusinessException(FiscalErrorCode.LOJA_SEM_EMPRESA_VINCULADA);
        }
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(loja.empresaId());
        ClienteFiscalDTO destinatario = destinatarioNfe.doPedido(pedido, codigoIbgeMunicipio);
        if (emitente.uf().equalsIgnoreCase(pedido.ufEntrega())) {
            throw recusa("Entrega dentro de " + emitente.uf() + ": emita a NFC-e do pedido");
        }

        Map<Long, ProdutoFiscalDTO> produtos = new LinkedHashMap<>();
        for (ItemPedidoLojaClienteDTO item : pedido.itens()) {
            if (item.produtoErpIdSnapshot() == null) {
                throw new BusinessException(FiscalErrorCode.ITEM_SEM_TRIBUTACAO_CONFIGURADA,
                        "Item '" + item.nomeSnapshot() + "' sem produto do ERP vinculado");
            }
            produtos.computeIfAbsent(item.produtoErpIdSnapshot(), cadastroClient::buscarProduto);
        }
        boolean regimeNormal = "3".equals(emitente.crt());
        LocalDate hoje = LocalDate.now(FUSO_BRASILIA);
        simplesNacional.verificar(emitente.crt(), hoje, produtos.values().stream().map(ProdutoFiscalDTO::ncmCodigo).toList());
        boolean classifica = regimeNormal || simplesNacional.ativo(emitente.crt(), hoje);
        boolean calcula = regimeNormal || simplesNacional.calculaGrupoRegular(emitente.crt(), hoje);
        var classificacoes = classifica ? notaService.validarIbsCbs(produtos.values()) : Map.<String, br.com.cactusdigital.erp.fiscal.client.dto.ClassificacaoIbsCbsDTO>of();
        var aliquotas = calcula ? cadastroClient.buscarAliquotasIbsCbs(hoje) : null;
        var extensoes = calcula ? notaService.extensoesIbsCbs(classificacoes.values()) : ExtensoesIbsCbs.NENHUMA;
        var regras = notaService.regrasTributarias(loja.empresaId(), emitente, destinatario, produtos.values());

        NotaFiscalEletronica nota = NotaFiscalEletronica.builder()
                .pedidoId(pedido.id())
                .codigoIbgeDestino(codigoIbgeMunicipio)
                .empresaId(loja.empresaId())
                .valorTotal(pedido.valorTotal())
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();

        // desconto (cupom) = subtotal + frete - total pago
        BigDecimal frete = zero(pedido.valorFrete());
        BigDecimal desconto = zero(pedido.valorSubtotal()).add(frete).subtract(pedido.valorTotal());
        if (desconto.signum() < 0) {
            throw recusa("Total do pedido maior que itens + frete: acréscimo não é emitido");
        }
        List<BigDecimal> pesos = pedido.itens().stream().map(ItemPedidoLojaClienteDTO::valorTotal).toList();
        List<BigDecimal> fretes = ratear(frete, pesos);
        List<BigDecimal> descontos = ratear(desconto, pesos);

        for (int i = 0; i < pedido.itens().size(); i++) {
            ItemPedidoLojaClienteDTO itemPedido = pedido.itens().get(i);
            ProdutoFiscalDTO produto = produtos.get(itemPedido.produtoErpIdSnapshot());
            VendaItemClienteDTO linha = new VendaItemClienteDTO(itemPedido.id(), produto.id(), itemPedido.quantidade(),
                    itemPedido.precoUnitario(), itemPedido.valorTotal().subtract(descontos.get(i)), descontos.get(i));
            NotaFiscalEletronicaItem item = notaService.montarItem(nota, i + 1, linha, produto, fretes.get(i));
            var regra = regras.get(produto.id());
            if (regra != null) {
                notaService.aplicarRegra(item, regra);
            }
            if (aliquotas != null) {
                calculadoraIbsCbs.calcularItem(item, classificacoes.get(produto.classificacaoIbsCbsPadrao()), aliquotas, extensoes);
            }
            if (simplesNacional.ativo(emitente.crt(), hoje)) {
                simplesNacional.aplicar(item, classificacoes.get(produto.classificacaoIbsCbsPadrao()), emitente.crt(), hoje);
            }
            nota.getItens().add(item);
        }
        if (nota.getItens().stream().anyMatch(item -> item.getValorSt() != null)) {
            throw recusa("ICMS-ST na venda online não é emitido (mudaria o valor já pago)");
        }
        calculadoraIbsCbs.totalizar(nota);

        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.reservarProximoNumeroNfe(loja.empresaId());
        nota.setSerie(configuracao.serieNfe());
        nota.setNumero(configuracao.proximoNumeroNfe());
        nota.setAmbiente("PRODUCAO".equalsIgnoreCase(configuracao.ambienteFiscal())
                ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO);
        return mapper.toResponse(repository.save(nota));
    }

    /** Rateio proporcional ao valor do item; o resto dos centavos vai no último. */
    static List<BigDecimal> ratear(BigDecimal total, List<BigDecimal> pesos) {
        BigDecimal soma = pesos.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal distribuido = BigDecimal.ZERO;
        for (int i = 0; i < pesos.size(); i++) {
            BigDecimal parte = i == pesos.size() - 1 ? total.subtract(distribuido)
                    : soma.signum() == 0 ? BigDecimal.ZERO
                    : total.multiply(pesos.get(i)).divide(soma, 2, RoundingMode.DOWN);
            partes.add(parte);
            distribuido = distribuido.add(parte);
        }
        return partes;
    }

    private static BigDecimal zero(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }

    private static BusinessException recusa(String motivo) {
        return new BusinessException(FiscalErrorCode.NFE_PEDIDO_NAO_SUPORTADA, motivo);
    }
}
