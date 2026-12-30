package br.com.cactusdigital.erp.os.client;

import br.com.cactusdigital.erp.common.client.ProdutoAtivo;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
@RequiredArgsConstructor
public class ProdutoCadastroClient {

    private final RestClient cadastroBaseRestClient;

    /** 422 para produto inativo ou excluído do cadastro. */
    public void exigirAtivo(Long produtoId) {
        ProdutoAtivo.exigir(cadastroBaseRestClient, List.of(produtoId));
    }
}
