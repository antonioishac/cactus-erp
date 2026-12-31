package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.dto.CartaCorrecaoRequest;
import br.com.cactusdigital.erp.fiscal.dto.CartaCorrecaoResponse;
import br.com.cactusdigital.erp.fiscal.entity.CartaCorrecaoNfe;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoCartaCorrecao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.CartaCorrecaoNfeRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.EventosNfe;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Carta de Correção Eletrônica (evento 110110) de NF-e {@code AUTORIZADA}. A CC-e não altera a nota: só registra, na
 * SEFAZ, a correção de campos que não mudam valor, destinatário, data ou quantidade (a SEFAZ confere o texto, não o
 * ERP). Máximo de 20 por nota; a sequência (nSeqEvento) avança só com carta homologada, então a rejeitada é tentada de
 * novo com o mesmo número. Toda tentativa processada fica registrada; falha de comunicação (502) não grava nada.
 */
@Service
@RequiredArgsConstructor
public class CartaCorrecaoNfeService {

    static final int LIMITE_POR_NOTA = 20;

    private final NotaFiscalEletronicaRepository notaRepository;
    private final CartaCorrecaoNfeRepository repository;
    private final CadastroClient cadastroClient;
    private final EventosNfe eventosNfe;
    private final TravaSomenteHomologacao travaHomologacao;
    private final FiscalMapper mapper;
    private final Transmissoes transmissoes;

    public CartaCorrecaoResponse corrigir(Long notaId, CartaCorrecaoRequest request) {
        String texto = request.texto().trim();
        AtomicInteger sequencia = new AtomicInteger();
        AtomicReference<CartaCorrecaoNfe> carta = new AtomicReference<>();
        // A reserva na nota impede que duas cartas disputem o mesmo nSeqEvento.
        transmissoes.evento(() -> {
            notaRepository.buscarParaAtualizar(notaId);
            return buscarNota(notaId);
        }, nota -> {
            if (nota.getSituacao() != SituacaoNotaFiscal.AUTORIZADA) {
                throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA,
                        "Só NF-e AUTORIZADA recebe carta de correção (situação atual: " + nota.getSituacao() + ")");
            }
            long homologadas = repository.countByNotaFiscalIdAndSituacao(notaId, SituacaoCartaCorrecao.HOMOLOGADA);
            if (homologadas >= LIMITE_POR_NOTA) {
                throw new BusinessException(FiscalErrorCode.CARTA_CORRECAO_LIMITE);
            }
            sequencia.set((int) homologadas + 1);
        }, nota -> {
            var configuracao = cadastroClient.buscarConfiguracaoFiscal(nota.getEmpresaId());
            travaHomologacao.verificar(configuracao, nota.getAmbiente());
            RetornoEventoSefaz retorno;
            try {
                retorno = eventosNfe.corrigir(nota, cadastroClient.buscarEmpresa(nota.getEmpresaId()), configuracao, texto, sequencia.get());
            } catch (FalhaComunicacaoSefazException ex) {
                throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ, ex.getMessage());
            }
            return atual -> carta.set(repository.save(CartaCorrecaoNfe.builder()
                    .notaFiscalId(notaId)
                    .sequencia((short) sequencia.get())
                    .texto(texto)
                    .situacao(retorno.homologado() ? SituacaoCartaCorrecao.HOMOLOGADA : SituacaoCartaCorrecao.REJEITADA)
                    .protocolo(retorno.protocolo())
                    .codigoStatusSefaz(retorno.codigoStatus())
                    .mensagemSefaz(truncar(retorno.codigoStatus() + " - " + retorno.motivo()))
                    .dataRegistro(retorno.homologado() ? retorno.dataRegistro() : null)
                    .xmlEvento(retorno.xml())
                    .build()));
        });
        return mapper.toResponse(carta.get());
    }

    @Transactional(readOnly = true)
    public List<CartaCorrecaoResponse> listar(Long notaId) {
        buscarNota(notaId);
        return repository.findByNotaFiscalIdOrderByIdDesc(notaId).stream().map(mapper::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public String buscarXml(Long notaId, Long cartaId) {
        CartaCorrecaoNfe carta = repository.findById(cartaId)
                .filter(c -> c.getNotaFiscalId().equals(notaId))
                .orElseThrow(() -> NotFoundException.of("Carta de correção", cartaId));
        if (carta.getXmlEvento() == null) {
            throw new BusinessException(FiscalErrorCode.XML_NAO_DISPONIVEL, "Carta de correção #" + cartaId + " sem retorno da SEFAZ");
        }
        return carta.getXmlEvento();
    }

    private NotaFiscalEletronica buscarNota(Long id) {
        return notaRepository.findById(id).orElseThrow(() -> NotFoundException.of("Nota fiscal eletrônica", id));
    }

    private static String truncar(String texto) {
        return texto.length() <= 500 ? texto : texto.substring(0, 500);
    }
}
