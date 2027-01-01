package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.FormaReembolso;

/**
 * @param reporEstoque false quando a mercadoria voltou sem condição de venda
 * @param formaReembolso DINHEIRO (padrão, quando omitido) ou VALE_TROCA
 */
public record ConcluirDevolucaoRequest(boolean reporEstoque, FormaReembolso formaReembolso,
        @jakarta.validation.constraints.Size(max = 60) String codigoRastreioTroca) {
}
