package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeDocumentoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.DfeEventoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNfeRecebida;
import br.com.cactusdigital.erp.fiscal.entity.TipoConteudoDfe;
import br.com.cactusdigital.erp.fiscal.repository.DfeDocumentoRecebidoRepository;
import br.com.cactusdigital.erp.fiscal.repository.DfeEventoRecebidoRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.DocumentoDfeInterpretado;
import br.com.cactusdigital.erp.fiscal.sefaz.DocumentoDistribuido;
import br.com.cactusdigital.erp.fiscal.sefaz.InterpretadorDocumentoDfe;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Grava o que a distribuição DF-e entregou, de forma idempotente: a mesma chave (NF-e) ou o mesmo NSU (evento) nunca
 * vira duas linhas. O procNFe promove um resumo já gravado; um resumo nunca rebaixa um procNFe. Roda dentro da
 * transação (e do lock do controle de NSU) de quem chama.
 */
@Component
@RequiredArgsConstructor
class ArmazenadorDfe {

    private static final Logger log = LoggerFactory.getLogger(ArmazenadorDfe.class);
    private static final String CANCELAMENTO = "110111";

    private final InterpretadorDocumentoDfe interpretador;
    private final DfeDocumentoRecebidoRepository documentoRepository;
    private final DfeEventoRecebidoRepository eventoRepository;

    /** @return {@code true} quando o documento era novo (ou promoveu um resumo); {@code false} quando repetido/ignorado. */
    boolean armazenar(Long empresaId, AmbienteFiscal ambiente, DocumentoDistribuido documento) {
        DocumentoDfeInterpretado lido = interpretador.interpretar(documento.xml());
        if (lido == null || lido.chaveAcesso() == null) {
            log.warn("Documento DF-e ignorado (NSU {}, schema {}): leiaute não reconhecido", documento.nsu(), documento.schema());
            return false;
        }
        return lido.natureza().evento()
                ? armazenarEvento(empresaId, ambiente, documento, lido)
                : armazenarNfe(empresaId, ambiente, documento, lido);
    }

    private boolean armazenarNfe(Long empresaId, AmbienteFiscal ambiente, DocumentoDistribuido documento, DocumentoDfeInterpretado lido) {
        boolean completo = lido.natureza() == DocumentoDfeInterpretado.Natureza.NFE_COMPLETA;
        Optional<DfeDocumentoRecebido> existente = documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(empresaId, ambiente, lido.chaveAcesso());
        if (existente.isEmpty()) {
            documentoRepository.save(DfeDocumentoRecebido.builder()
                    .empresaId(empresaId).ambiente(ambiente).chaveAcesso(lido.chaveAcesso()).nsu(documento.nsu())
                    .tipoConteudo(completo ? TipoConteudoDfe.COMPLETO : TipoConteudoDfe.RESUMO)
                    .cnpjEmitente(lido.cnpjEmitente()).nomeEmitente(truncar(lido.nomeEmitente(), 100)).inscricaoEstadual(lido.inscricaoEstadual())
                    .dataEmissao(lido.dataEmissao()).valorTotal(lido.valorTotal()).situacaoNfe(lido.situacaoNfe()).protocolo(lido.protocolo())
                    .xml(documento.xml())
                    .build());
            return true;
        }
        DfeDocumentoRecebido atual = existente.get();
        if (!completo || atual.getTipoConteudo() == TipoConteudoDfe.COMPLETO) {
            return false;
        }
        atual.setTipoConteudo(TipoConteudoDfe.COMPLETO);
        atual.setNsu(documento.nsu());
        atual.setXml(documento.xml());
        preencherSeVazio(atual, lido);
        documentoRepository.save(atual);
        return true;
    }

    private static void preencherSeVazio(DfeDocumentoRecebido atual, DocumentoDfeInterpretado lido) {
        if (atual.getCnpjEmitente() == null) {
            atual.setCnpjEmitente(lido.cnpjEmitente());
        }
        if (atual.getNomeEmitente() == null) {
            atual.setNomeEmitente(truncar(lido.nomeEmitente(), 100));
        }
        if (atual.getInscricaoEstadual() == null) {
            atual.setInscricaoEstadual(lido.inscricaoEstadual());
        }
        if (atual.getDataEmissao() == null) {
            atual.setDataEmissao(lido.dataEmissao());
        }
        if (atual.getValorTotal() == null) {
            atual.setValorTotal(lido.valorTotal());
        }
        if (atual.getSituacaoNfe() == null) {
            atual.setSituacaoNfe(lido.situacaoNfe());
        }
        if (atual.getProtocolo() == null) {
            atual.setProtocolo(lido.protocolo());
        }
    }

    private boolean armazenarEvento(Long empresaId, AmbienteFiscal ambiente, DocumentoDistribuido documento, DocumentoDfeInterpretado lido) {
        if (eventoRepository.existsByEmpresaIdAndAmbienteAndNsu(empresaId, ambiente, documento.nsu())) {
            return false;
        }
        eventoRepository.save(DfeEventoRecebido.builder()
                .empresaId(empresaId).ambiente(ambiente).nsu(documento.nsu()).chaveAcesso(lido.chaveAcesso())
                .tipoEvento(lido.tipoEvento() == null ? "" : lido.tipoEvento())
                .sequencia(lido.sequenciaEvento() == null ? 1 : lido.sequenciaEvento())
                .descricao(truncar(lido.descricaoEvento(), 100)).dataEvento(lido.dataEvento()).protocolo(lido.protocolo())
                .xml(documento.xml())
                .build());
        documentoRepository.findByEmpresaIdAndAmbienteAndChaveAcesso(empresaId, ambiente, lido.chaveAcesso())
                .ifPresent(nfe -> refletirEvento(nfe, lido.tipoEvento()));
        return true;
    }

    /** Cancelamento marca a NF-e; manifestação feita fora daqui só preenche quem ainda não tem (ou completa a ciência). */
    private void refletirEvento(DfeDocumentoRecebido nfe, String tipoEvento) {
        if (CANCELAMENTO.equals(tipoEvento)) {
            nfe.setSituacaoNfe(SituacaoNfeRecebida.CANCELADA);
            documentoRepository.save(nfe);
            return;
        }
        for (var tipo : br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao.values()) {
            if (tipo.codigo().equals(tipoEvento)) {
                SituacaoManifestacaoDfe atual = nfe.getSituacaoManifestacao();
                boolean semConclusao = atual == SituacaoManifestacaoDfe.NAO_MANIFESTADA || atual == SituacaoManifestacaoDfe.CIENCIA;
                if (semConclusao && (atual == SituacaoManifestacaoDfe.NAO_MANIFESTADA || tipo.conclusiva())) {
                    nfe.setSituacaoManifestacao(tipo.situacaoResultante());
                    documentoRepository.save(nfe);
                }
                return;
            }
        }
    }

    private static String truncar(String texto, int limite) {
        return texto == null || texto.length() <= limite ? texto : texto.substring(0, limite);
    }
}
