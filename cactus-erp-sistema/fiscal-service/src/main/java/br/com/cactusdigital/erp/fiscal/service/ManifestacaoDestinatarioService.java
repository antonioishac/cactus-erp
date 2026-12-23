package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.dto.DfeManifestacaoResponse;
import br.com.cactusdigital.erp.fiscal.dto.ManifestarDfeRequest;
import br.com.cactusdigital.erp.fiscal.entity.DfeDocumentoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.DfeManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoRegistroManifestacao;
import br.com.cactusdigital.erp.fiscal.entity.TipoManifestacao;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.repository.DfeDocumentoRecebidoRepository;
import br.com.cactusdigital.erp.fiscal.repository.DfeManifestacaoRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.ManifestacaoDestinatario;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Manifestação do destinatário sobre uma NF-e recebida (ciência 210210, confirmação 210200, desconhecimento 210220,
 * operação não realizada 210240). Idempotente por empresa+ambiente+chave+tipo: repetir um pedido já registrado devolve
 * o registro existente sem falar com a SEFAZ. Só uma manifestação conclusiva por NF-e. Passa pela
 * {@link TravaSomenteHomologacao} antes de qualquer acesso ao token.
 */
@Service
@RequiredArgsConstructor
public class ManifestacaoDestinatarioService {

    static final int JUSTIFICATIVA_MIN = 15;
    static final int JUSTIFICATIVA_MAX = 255;

    private final DfeDocumentoRecebidoRepository documentoRepository;
    private final DfeManifestacaoRepository repository;
    private final CadastroClient cadastroClient;
    private final ManifestacaoDestinatario manifestacao;
    private final TravaSomenteHomologacao travaHomologacao;

    /** @return a manifestação e se ela foi criada agora ({@code false} = já existia, nada foi enviado). */
    @Transactional
    public Resultado manifestar(Long documentoId, ManifestarDfeRequest request) {
        DfeDocumentoRecebido documento = documentoRepository.buscarParaAtualizar(documentoId)
                .orElseThrow(() -> NotFoundException.of("Documento DF-e", documentoId));
        TipoManifestacao tipo = request.tipo();
        String justificativa = justificativaDe(tipo, request.justificativa());

        var configuracao = cadastroClient.buscarConfiguracaoFiscal(documento.getEmpresaId());
        travaHomologacao.verificar(configuracao, documento.getAmbiente());

        var existente = repository.findByEmpresaIdAndAmbienteAndChaveAcessoAndTipoAndSituacao(documento.getEmpresaId(),
                documento.getAmbiente(), documento.getChaveAcesso(), tipo, SituacaoRegistroManifestacao.REGISTRADA);
        if (existente.isPresent()) {
            return new Resultado(DfeManifestacaoResponse.de(existente.get()), false);
        }
        validarSequencia(documento, tipo);

        RetornoEventoSefaz retorno;
        try {
            retorno = manifestacao.manifestar(documento.getAmbiente(), cadastroClient.buscarEmpresa(documento.getEmpresaId()), configuracao,
                    documento.getChaveAcesso(), tipo, justificativa);
        } catch (FalhaComunicacaoSefazException ex) {
            throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ, ex.getMessage());
        }
        DfeManifestacao salva = repository.save(DfeManifestacao.builder()
                .documentoId(documento.getId()).empresaId(documento.getEmpresaId()).ambiente(documento.getAmbiente())
                .chaveAcesso(documento.getChaveAcesso()).tipo(tipo).justificativa(justificativa)
                .situacao(retorno.homologado() ? SituacaoRegistroManifestacao.REGISTRADA : SituacaoRegistroManifestacao.REJEITADA)
                .registrada(retorno.homologado() ? (short) 1 : null)
                .protocolo(retorno.protocolo()).codigoStatusSefaz(retorno.codigoStatus())
                .mensagemSefaz(truncar(retorno.codigoStatus() + " - " + retorno.motivo()))
                .dataRegistro(retorno.homologado() ? retorno.dataRegistro() : null)
                .xmlEvento(retorno.xml())
                .build());
        if (retorno.homologado()) {
            documento.setSituacaoManifestacao(tipo.situacaoResultante());
            documentoRepository.save(documento);
        }
        return new Resultado(DfeManifestacaoResponse.de(salva), true);
    }

    @Transactional(readOnly = true)
    public List<DfeManifestacaoResponse> listar(Long documentoId) {
        if (!documentoRepository.existsById(documentoId)) {
            throw NotFoundException.of("Documento DF-e", documentoId);
        }
        return repository.findByDocumentoIdOrderByIdDesc(documentoId).stream().map(DfeManifestacaoResponse::de).toList();
    }

    /** Depois de uma manifestação conclusiva nenhuma outra (nem ciência) é aceita; a conclusiva igual já foi tratada como idempotente. */
    private static void validarSequencia(DfeDocumentoRecebido documento, TipoManifestacao tipo) {
        SituacaoManifestacaoDfe atual = documento.getSituacaoManifestacao();
        boolean concluida = atual == SituacaoManifestacaoDfe.CONFIRMADA || atual == SituacaoManifestacaoDfe.DESCONHECIDA
                || atual == SituacaoManifestacaoDfe.NAO_REALIZADA;
        if (concluida && tipo.situacaoResultante() != atual) {
            throw new ConflictException(FiscalErrorCode.DFE_MANIFESTACAO_CONFLITO,
                    "A NF-e já tem manifestação conclusiva (" + atual + "); pedido: " + tipo);
        }
    }

    private static String justificativaDe(TipoManifestacao tipo, String texto) {
        if (!tipo.exigeJustificativa()) {
            return null;
        }
        String limpa = texto == null ? "" : texto.trim();
        if (limpa.length() < JUSTIFICATIVA_MIN || limpa.length() > JUSTIFICATIVA_MAX) {
            throw new BusinessException(FiscalErrorCode.DFE_MANIFESTACAO_JUSTIFICATIVA);
        }
        return limpa;
    }

    private static String truncar(String texto) {
        return texto.length() <= 500 ? texto : texto.substring(0, 500);
    }

    public record Resultado(DfeManifestacaoResponse manifestacao, boolean criada) {
    }
}
