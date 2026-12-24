package br.com.cactusdigital.erp.compras.client;

import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** NF-e recebidas pela distribuição DF-e, consultadas no fiscal-service. */
@Slf4j
@Service
@RequiredArgsConstructor
public class FiscalClient {

    private final RestClient fiscalRestClient;

    public record DocumentoDfe(Long id, Long empresaId, String chaveAcesso, String tipoConteudo, String situacaoNfe) {
    }

    private record Pagina(List<DocumentoDfe> conteudo) {
    }

    public DocumentoDfe buscarDocumento(Long id) {
        return consultar(() -> fiscalRestClient.get().uri("/api/v1/dfe/documentos/{id}", id)
                .retrieve().body(DocumentoDfe.class));
    }

    public byte[] baixarXml(Long id) {
        return consultar(() -> fiscalRestClient.get().uri("/api/v1/dfe/documentos/{id}/xml", id)
                .retrieve().body(byte[].class));
    }

    /**
     * Situação conhecida pela distribuição DF-e ({@code AUTORIZADA}, {@code CANCELADA}...). Consulta de apoio:
     * indisponibilidade do fiscal-service não bloqueia a entrada de um XML autorizado.
     */
    public Optional<String> situacaoPorChave(Long empresaId, String chave) {
        try {
            Pagina pagina = fiscalRestClient.get()
                    .uri("/api/v1/dfe/documentos?empresaId={empresaId}&busca={chave}&size=5", empresaId, chave)
                    .retrieve().body(Pagina.class);
            return pagina.conteudo().stream()
                    .filter(d -> chave.equals(d.chaveAcesso()) && d.situacaoNfe() != null)
                    .map(DocumentoDfe::situacaoNfe).findFirst();
        } catch (RestClientException ex) {
            log.warn("Não foi possível consultar a situação da NF-e no fiscal-service: {}", ex.toString());
            return Optional.empty();
        }
    }

    private <T> T consultar(Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (RestClientException ex) {
            throw new BusinessException(ComprasErrorCode.FALHA_INTEGRACAO_FISCAL,
                    "Falha ao consultar o fiscal-service: " + ex.getMessage());
        }
    }
}
