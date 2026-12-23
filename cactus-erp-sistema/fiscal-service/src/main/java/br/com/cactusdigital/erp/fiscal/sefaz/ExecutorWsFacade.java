package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.nfe.NFeConfig;
import com.fincatto.documentofiscal.nfe400.webservices.WSFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Abre o {@link WSFacade} da biblioteca, executa uma chamada e traduz as falhas no padrão do módulo: erro ao preparar
 * a conexão/certificado vira {@code CERTIFICADO_INVALIDO}; validador de leiaute da biblioteca (nada foi enviado) vira
 * {@code DOCUMENTO_FISCAL_INVALIDO}; qualquer outra falha vira {@link FalhaComunicacaoSefazException}. Injetável para
 * os testes trocarem a biblioteca por um mock.
 */
@Component
class ExecutorWsFacade {

    private static final Logger log = LoggerFactory.getLogger(ExecutorWsFacade.class);

    <T> T executar(NFeConfig config, String referencia, Chamada<T> chamada) {
        WSFacade facade;
        try {
            facade = criarFacade(config);
        } catch (Exception ex) {
            throw new BusinessException(FiscalErrorCode.CERTIFICADO_INVALIDO, "Não foi possível preparar a conexão com a SEFAZ: " + ex.getMessage());
        }
        try (facade) {
            return chamada.executar(facade);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, ex.getMessage());
        } catch (Exception ex) {
            log.warn("SEFAZ sem resposta utilizável ({})", referencia, ex);
            throw new FalhaComunicacaoSefazException(null, ex);
        }
    }

    /** Ponto de substituição nos testes. */
    WSFacade criarFacade(NFeConfig config) throws Exception {
        return new WSFacade(config);
    }

    @FunctionalInterface
    interface Chamada<T> {
        T executar(WSFacade facade) throws Exception;
    }
}
