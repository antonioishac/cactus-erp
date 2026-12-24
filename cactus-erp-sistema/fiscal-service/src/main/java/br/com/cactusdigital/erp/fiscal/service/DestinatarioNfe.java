package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.LojaVirtualClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EnderecoClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.PedidoLojaClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Destinatário de uma NF-e: cliente do cadastro (venda do ERP) ou o comprador do pedido da loja. */
@Component
@RequiredArgsConstructor
public class DestinatarioNfe {

    private final CadastroClient cadastroClient;
    private final LojaVirtualClient lojaVirtualClient;

    public ClienteFiscalDTO resolver(NotaFiscalEletronica nota) {
        return nota.getPedidoId() == null
                ? cadastroClient.buscarCliente(nota.getClienteId())
                : doPedido(lojaVirtualClient.buscarPedido(nota.getPedidoId()), nota.getCodigoIbgeDestino());
    }

    public ClienteFiscalDTO doPedido(PedidoLojaClienteDTO pedido, Integer codigoIbge) {
        String cpf = pedido.clienteCpf() == null ? "" : pedido.clienteCpf().replaceAll("\\D", "");
        if (cpf.length() != 11) {
            throw recusa("Pedido sem CPF do comprador");
        }
        DFUnidadeFederativa uf = pedido.ufEntrega() == null ? null
                : DFUnidadeFederativa.valueOfCodigo(pedido.ufEntrega().toUpperCase());
        if (uf == null || codigoIbge == null || codigoIbge < 1_000_000 || codigoIbge > 9_999_999
                || !String.valueOf(codigoIbge).startsWith(uf.getCodigoIbge())) {
            throw recusa("Informe o código IBGE (7 dígitos) do município de entrega, da UF " + pedido.ufEntrega());
        }
        EnderecoClienteDTO endereco = new EnderecoClienteDTO(pedido.logradouroEntrega(), pedido.numeroEntrega(),
                pedido.complementoEntrega(), pedido.bairroEntrega(), pedido.cepEntrega(), pedido.municipioEntrega(),
                uf.getCodigo(), codigoIbge, Integer.valueOf(uf.getCodigoIbge()));
        return new ClienteFiscalDTO(null, pedido.clienteNome(), "FISICA", cpf, null, pedido.clienteEmail(), List.of(endereco), null);
    }

    private static BusinessException recusa(String motivo) {
        return new BusinessException(FiscalErrorCode.NFE_PEDIDO_NAO_SUPORTADA, motivo);
    }
}
