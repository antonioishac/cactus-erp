package br.com.cactusdigital.erp.compras.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

/**
 * Traduz a falha de uma chamada a outro serviço em mensagem para o usuário. Recusa de regra (4xx) repassa o
 * {@code detail} do outro serviço; o resto vira falha de integração sem expor URL nem JSON (ficam no log).
 */
final class FalhaRemota {

    private static final Logger LOG = LoggerFactory.getLogger(FalhaRemota.class);

    private FalhaRemota() {
    }

    static BusinessException de(RestClientException ex, ComprasErrorCode integracao, String acao) {
        LOG.warn("{}: {}", acao, ex.getMessage());
        if (ex instanceof HttpClientErrorException recusa) {
            int status = recusa.getStatusCode().value();
            if (status == 401 || status == 403) {
                return new BusinessException(ComprasErrorCode.OPERACAO_RECUSADA,
                        acao + ": seu usuário não tem permissão para essa operação");
            }
            String detalhe = detalhe(recusa);
            if (detalhe != null) {
                return new BusinessException(ComprasErrorCode.OPERACAO_RECUSADA, acao + ": " + detalhe);
            }
        }
        return new BusinessException(integracao, acao + ": o serviço não respondeu como esperado; tente novamente");
    }

    private static String detalhe(HttpClientErrorException ex) {
        try {
            Map<?, ?> corpo = ex.getResponseBodyAs(Map.class);
            return corpo != null && corpo.get("detail") instanceof String texto && !texto.isBlank() ? texto : null;
        } catch (RuntimeException semCorpo) {
            return null;
        }
    }
}
