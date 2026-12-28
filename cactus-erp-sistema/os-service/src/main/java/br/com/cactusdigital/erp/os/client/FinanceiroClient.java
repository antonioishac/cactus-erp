package br.com.cactusdigital.erp.os.client;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.os.exception.OsErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Títulos a receber da OS no {@code financeiro-service}; as duas operações são idempotentes. */
@Service
@RequiredArgsConstructor
public class FinanceiroClient {

    private final RestClient financeiroRestClient;

    public record Parcela(Integer numeroParcela, LocalDate dataVencimento, BigDecimal valor) {
    }

    public record Titulos(Long osId, Long empresaId, Long clienteId, LocalDate dataEmissao, List<Parcela> parcelas) {
    }

    public void gerar(Titulos titulos) {
        try {
            financeiroRestClient.post().uri("/api/v1/contas-receber/de-os").body(titulos).retrieve().toBodilessEntity();
        } catch (RestClientException ex) {
            throw falha(ex);
        }
    }

    /** 409 (título com baixa ou renegociado): nada é cancelado. */
    public void cancelar(Long osId) {
        try {
            financeiroRestClient.post().uri("/api/v1/contas-receber/de-os/{osId}/cancelar", osId)
                    .retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Conflict ex) {
            throw new ConflictException(OsErrorCode.TITULO_COM_BAIXA);
        } catch (RestClientException ex) {
            throw falha(ex);
        }
    }

    private static BusinessException falha(RestClientException ex) {
        return new BusinessException(OsErrorCode.FALHA_INTEGRACAO_FINANCEIRO,
                "Falha na integração com o financeiro: " + ex.getMessage());
    }
}
