package br.com.cactusdigital.erp.vendas.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.vendas.client.EstoqueClient;
import br.com.cactusdigital.erp.vendas.client.EmpresasDoUsuarioClient;
import br.com.cactusdigital.erp.vendas.exception.VendasErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** A venda pode sair do depósito de outra filial, desde que o usuário tenha acesso ao estoque dela. */
@Service
@RequiredArgsConstructor
public class DepositoOrigemService {

    private final EstoqueClient estoqueClient;
    private final EmpresasDoUsuarioClient empresasDoUsuario;

    public void exigirAcesso(Long empresaDaVenda, Long depositoId) {
        Long empresaDoDeposito = estoqueClient.empresaDoDeposito(depositoId);
        if (!empresaDaVenda.equals(empresaDoDeposito) && !empresasDoUsuario.consultaEstoqueDe(empresaDoDeposito)) {
            throw new BusinessException(VendasErrorCode.VENDA_DEPOSITO_SEM_ACESSO);
        }
    }
}
