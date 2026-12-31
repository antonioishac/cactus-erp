package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.DevolverNotaFiscalRequest;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalEletronicaResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * NF-e de devolução de venda ({@code finNFe=4}, entrada) emitida pela própria empresa para destinatário não
 * contribuinte (contribuinte emite a nota dele). Compõe um RASCUNHO a partir da NF-e AUTORIZADA: mesma tributação,
 * proporcional à quantidade devolvida, CFOP de entrada correspondente e a chave original referenciada. A
 * transmissão é a de sempre ({@code NotaFiscalEletronicaService#emitir}).
 */
@Service
@RequiredArgsConstructor
public class DevolucaoNfeService {

    /** CFOP da venda → CFOP de entrada da devolução. CFOP fora da tabela é recusado, não adivinhado. */
    private static final Map<String, String> CFOP_DEVOLUCAO = Map.of(
            "5101", "1201", "5102", "1202", "5401", "1410", "5403", "1411", "5405", "1411",
            "6101", "2201", "6102", "2202", "6107", "2201", "6108", "2202", "6403", "2411");

    private static final String[] VALORES_2_CASAS = {"valorBaseIbsCbs", "valorIbsUf", "valorIbsMunicipio", "valorIbs",
            "valorCbs", "valorDiferimentoIbsUf", "valorDiferimentoIbsMunicipio", "valorDiferimentoCbs",
            "valorTributoRegIbsUf", "valorTributoRegIbsMunicipio", "valorTributoRegCbs", "valorBaseSt", "valorSt",
            "valorCreditoSn", "valorFrete", "valorBaseUfDestino", "valorIcmsUfDestino", "valorFcpDestino"};
    private static final String[] VALORES_6_CASAS = {"valorTotal", "valorDesconto", "valorBaseIcms", "valorIcms",
            "valorIpi", "valorPis", "valorCofins"};

    private final NotaFiscalEletronicaRepository repository;
    private final CadastroClient cadastroClient;
    private final FiscalMapper mapper;
    private final CalculadoraIbsCbs calculadoraIbsCbs;

    @Transactional
    public NotaFiscalEletronicaResponse devolver(Long notaId, DevolverNotaFiscalRequest request) {
        repository.buscarParaAtualizar(notaId); // duas devoluções simultâneas não passam do saldo
        NotaFiscalEletronica original = repository.findById(notaId)
                .orElseThrow(() -> NotFoundException.of("Nota fiscal eletrônica", notaId));
        Transmissoes.exigirLivre(original); // cancelamento em andamento
        if (original.getSituacao() != SituacaoNotaFiscal.AUTORIZADA || original.getNotaOrigemId() != null) {
            throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA,
                    "Só uma NF-e de venda AUTORIZADA pode ser devolvida");
        }
        // Comprador da loja (pedido) é sempre pessoa física não contribuinte.
        ClienteFiscalDTO destinatario = original.getPedidoId() != null ? null : cadastroClient.buscarCliente(original.getClienteId());
        if (destinatario != null && destinatario.inscricaoEstadual() != null && !destinatario.inscricaoEstadual().isBlank()) {
            throw new BusinessException(FiscalErrorCode.DEVOLUCAO_NAO_SUPORTADA,
                    "Destinatário contribuinte do ICMS: a nota de devolução é emitida por ele");
        }

        NotaFiscalEletronica devolucao = NotaFiscalEletronica.builder()
                .vendaId(original.getVendaId())
                .empresaId(original.getEmpresaId())
                .clienteId(original.getClienteId())
                .pedidoId(original.getPedidoId())
                .codigoIbgeDestino(original.getCodigoIbgeDestino())
                .notaOrigemId(original.getId())
                .chaveReferenciada(original.getChaveAcesso())
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();
        montarItens(original, devolucao, request);
        devolucao.setValorTotal(devolucao.getItens().stream()
                .map(i -> i.baseOperacao().add(i.getValorSt() == null ? BigDecimal.ZERO : i.getValorSt()))
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        calculadoraIbsCbs.totalizar(devolucao);

        // Numeração por último: toda recusa acontece antes de consumir um número.
        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.reservarProximoNumeroNfe(original.getEmpresaId());
        devolucao.setSerie(configuracao.serieNfe());
        devolucao.setNumero(configuracao.proximoNumeroNfe());
        devolucao.setAmbiente("PRODUCAO".equalsIgnoreCase(configuracao.ambienteFiscal())
                ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO);
        return mapper.toResponse(repository.save(devolucao));
    }

    private void montarItens(NotaFiscalEletronica original, NotaFiscalEletronica devolucao, DevolverNotaFiscalRequest request) {
        Map<Integer, BigDecimal> pedidos = new LinkedHashMap<>();
        if (request != null && request.itens() != null) {
            for (var item : request.itens()) {
                if (pedidos.put(item.numeroItem(), item.quantidade()) != null) {
                    throw new BusinessException(FiscalErrorCode.DEVOLUCAO_NAO_SUPORTADA, "Item " + item.numeroItem() + " repetido");
                }
            }
        }
        // Já devolvido por item de origem (o número do item da devolução não coincide: casa por produto e valor unitário).
        Map<String, BigDecimal> devolvido = repository.buscarDevolucoesAtivas(original.getId()).stream()
                .flatMap(n -> n.getItens().stream())
                .collect(Collectors.toMap(DevolucaoNfeService::chave, NotaFiscalEletronicaItem::getQuantidade, BigDecimal::add));
        int numero = 1;
        for (NotaFiscalEletronicaItem origem : original.getItens().stream()
                .sorted(java.util.Comparator.comparing(NotaFiscalEletronicaItem::getNumeroItem)).toList()) {
            BigDecimal jaDevolvido = devolvido.getOrDefault(chave(origem), BigDecimal.ZERO).min(origem.getQuantidade());
            devolvido.computeIfPresent(chave(origem), (k, v) -> v.subtract(jaDevolvido));
            BigDecimal saldo = origem.getQuantidade().subtract(jaDevolvido);
            BigDecimal quantidade = pedidos.isEmpty() ? saldo : pedidos.remove(origem.getNumeroItem());
            if (quantidade == null || (pedidos.isEmpty() && quantidade.signum() == 0)) {
                continue;
            }
            if (quantidade.signum() <= 0 || quantidade.compareTo(saldo) > 0) {
                throw new BusinessException(FiscalErrorCode.DEVOLUCAO_NAO_SUPORTADA,
                        "Item " + origem.getNumeroItem() + ": quantidade " + quantidade.toPlainString()
                                + " fora do saldo a devolver (" + saldo.stripTrailingZeros().toPlainString() + ")");
            }
            devolucao.getItens().add(item(devolucao, origem, numero++, quantidade));
        }
        if (!pedidos.isEmpty()) {
            throw new BusinessException(FiscalErrorCode.DEVOLUCAO_NAO_SUPORTADA, "Itens inexistentes na NF-e: " + pedidos.keySet());
        }
        if (devolucao.getItens().isEmpty()) {
            throw new BusinessException(FiscalErrorCode.DEVOLUCAO_NAO_SUPORTADA, "Não há saldo a devolver nesta NF-e");
        }
    }

    private static String chave(NotaFiscalEletronicaItem item) {
        return item.getProdutoId() + "|" + item.getValorUnitario().stripTrailingZeros().toPlainString();
    }

    private NotaFiscalEletronicaItem item(NotaFiscalEletronica devolucao, NotaFiscalEletronicaItem origem, int numero,
                                          BigDecimal quantidade) {
        String cfopVenda = origem.getCfop() == null || origem.getCfop().isBlank() ? "5102" : origem.getCfop();
        String cfop = CFOP_DEVOLUCAO.get(cfopVenda);
        if (cfop == null) {
            throw new BusinessException(FiscalErrorCode.DEVOLUCAO_NAO_SUPORTADA,
                    "Item " + origem.getNumeroItem() + ": CFOP " + cfopVenda + " sem CFOP de devolução conhecido");
        }
        NotaFiscalEletronicaItem item = NotaFiscalEletronicaItem.builder().build();
        BeanUtils.copyProperties(origem, item, "id", "notaFiscal", "dataCriacao", "dataAtualizacao", "criadoPor", "atualizadoPor");
        item.setNotaFiscal(devolucao);
        item.setNumeroItem(numero);
        item.setCfop(cfop);
        item.setQuantidade(quantidade);
        if (quantidade.compareTo(origem.getQuantidade()) != 0) {
            proporcionalizar(item, quantidade, origem.getQuantidade(), VALORES_2_CASAS, 2);
            proporcionalizar(item, quantidade, origem.getQuantidade(), VALORES_6_CASAS, 6);
        }
        return item;
    }

    private static void proporcionalizar(NotaFiscalEletronicaItem item, BigDecimal quantidade, BigDecimal total,
                                         String[] campos, int casas) {
        var bean = new org.springframework.beans.BeanWrapperImpl(item);
        for (String campo : campos) {
            BigDecimal valor = (BigDecimal) bean.getPropertyValue(campo);
            if (valor != null) {
                bean.setPropertyValue(campo, valor.multiply(quantidade).divide(total, casas, RoundingMode.HALF_UP));
            }
        }
    }
}
