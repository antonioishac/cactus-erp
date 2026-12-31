package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.CancelarPedidoRequest;
import br.com.cactusdigital.erp.loja.dto.PedidoPdvResponse;
import br.com.cactusdigital.erp.loja.entity.EtapaDelivery;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.OpcaoEscolhida;
import br.com.cactusdigital.erp.loja.entity.Pedido;
import br.com.cactusdigital.erp.loja.entity.SituacaoPedido;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import br.com.cactusdigital.erp.loja.repository.PedidoPdvRepository;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Pedidos das lojas de uma filial para o PDV. Avançar só muda a etapa; cancelar estorna como no painel. */
@Service
@RequiredArgsConstructor
public class PedidoPdvService {

    private static final String ENTREGUE = "ENTREGUE";

    private final PedidoPdvRepository repository;
    private final LojaRepository lojas;
    private final PedidoService pedidoService;

    @Transactional(readOnly = true)
    public List<PedidoPdvResponse> abertos(Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        List<Long> lojaIds = lojas.findByEmpresaId(empresaId).stream().map(Loja::getId).toList();
        if (lojaIds.isEmpty()) {
            return List.of();
        }
        return repository.abertos(lojaIds, List.of(SituacaoPedido.PAGO, SituacaoPedido.EM_SEPARACAO, SituacaoPedido.ENVIADO))
                .stream()
                // ENVIADO por transportadora não é assunto do balcão: só o que saiu para entrega própria.
                .filter(p -> p.getSituacao() != SituacaoPedido.ENVIADO || p.getEtapa() == EtapaDelivery.SAIU_PARA_ENTREGA)
                .map(PedidoPdvService::resposta)
                .toList();
    }

    /** {@code etapa}: EM_PREPARO, PRONTO, SAIU_PARA_ENTREGA ou ENTREGUE. */
    @Transactional
    public void avancar(Long empresaId, Long id, String etapa) {
        exigirDaFilial(empresaId, id);
        if (ENTREGUE.equals(etapa)) {
            pedidoService.marcarEntregue(id);
        } else {
            EtapaDelivery destino = Arrays.stream(EtapaDelivery.values()).filter(e -> e.name().equals(etapa)).findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Etapa inválida: " + etapa));
            pedidoService.marcarEtapa(id, destino);
        }
    }

    /** Sem transação aqui: o reembolso do cancelamento vai ao gateway fora dela. */
    public void cancelar(Long empresaId, Long id, CancelarPedidoRequest request) {
        exigirDaFilial(empresaId, id);
        pedidoService.cancelar(id, request);
    }

    private void exigirDaFilial(Long empresaId, Long id) {
        Pedido pedido = pedidoService.buscarEntidade(id);
        if (lojas.findById(pedido.getLojaId()).map(Loja::getEmpresaId).filter(empresaId::equals).isEmpty()) {
            throw NotFoundException.of("Pedido", id);
        }
    }

    private static PedidoPdvResponse resposta(Pedido p) {
        boolean retirada = FreteService.RETIRADA_NA_LOJA.equals(p.getServicoFrete());
        var cliente = p.getClienteLoja();
        String endereco = retirada ? "" : Stream.of(p.getLogradouroEntrega(), p.getNumeroEntrega(),
                        p.getComplementoEntrega(), p.getBairroEntrega(), p.getMunicipioEntrega())
                .filter(Objects::nonNull).filter(s -> !s.isBlank()).collect(Collectors.joining(", "));
        return new PedidoPdvResponse(p.getId(), p.getDataCriacao(), status(p), proxima(p, retirada), retirada,
                cliente == null ? null : cliente.getNome(), cliente == null ? null : cliente.getTelefone(), endereco,
                p.getFormaPagamento().name(), p.getFormaPagamento().naEntrega() && p.getDataPagamento() == null,
                p.getTrocoPara(), p.getValorTotal(),
                p.getItens().stream().map(i -> new PedidoPdvResponse.Item(i.getQuantidade(),
                        i.getNomeSnapshot() + OpcaoEscolhida.descrever(i.getOpcoes()), i.getObservacao())).toList());
    }

    private static String status(Pedido p) {
        if (p.getEtapa() != null) {
            return p.getEtapa().name();
        }
        return p.getSituacao() == SituacaoPedido.PAGO ? "NOVO" : "EM_PREPARO";
    }

    private static String proxima(Pedido p, boolean retirada) {
        if (p.getSituacao() == SituacaoPedido.PAGO && p.getEtapa() == null) {
            return EtapaDelivery.EM_PREPARO.name();
        }
        if (p.getSituacao() == SituacaoPedido.ENVIADO) {
            return ENTREGUE;
        }
        if (p.getEtapa() == EtapaDelivery.PRONTO) {
            return retirada ? ENTREGUE : EtapaDelivery.SAIU_PARA_ENTREGA.name();
        }
        return EtapaDelivery.PRONTO.name();
    }
}
