package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.VendaClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.VendaFreteClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.CancelarCteRequest;
import br.com.cactusdigital.erp.fiscal.dto.CteCabecalhoResponse;
import br.com.cactusdigital.erp.fiscal.dto.GerarCteDocumentoRequest;
import br.com.cactusdigital.erp.fiscal.dto.GerarCteDeVendaRequest;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.CteComponente;
import br.com.cactusdigital.erp.fiscal.entity.CteDocumentoTransportado;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.TipoDocumentoTransportado;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.entity.TipoTomadorCte;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.CteCabecalhoRepository;
import br.com.cactusdigital.erp.fiscal.repository.MdfeCabecalhoRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.time.Duration;
import java.util.List;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import br.com.cactusdigital.erp.fiscal.sefaz.EmissorCte;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoCte;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compõe e emite um CT-e (modelo 57, modal Rodoviário) a partir do frete de uma
 * {@code VendaCabecalho} (vendas-service, Fase 7) já {@code CONFIRMADA} e com
 * {@code VendaFrete} definido (transportadora obrigatória). Mesma máquina de estados de
 * {@code NotaFiscalEletronicaService}: {@code RASCUNHO} → (emitir) → {@code ENVIADA} →
 * {@code AUTORIZADA}/{@code REJEITADA} ou {@code ERRO}.
 * <p>
 * Cancelamento (evento 110111): ver {@link #cancelar}. Ver Javadoc de
 * {@link br.com.cactusdigital.erp.fiscal.entity.CteCabecalho} pro detalhamento completo
 * do que está fora de escopo nesta fase (modais não-rodoviários, expedidor/recebedor,
 * cobrança/duplicata, carga perigosa, vínculo com NF-e transportada).
 */
@Service
@RequiredArgsConstructor
public class CteCabecalhoService {

    private final CteCabecalhoRepository repository;
    private final VendaClient vendaClient;
    private final CadastroClient cadastroClient;
    private final NotaFiscalEletronicaRepository nfeRepository;
    private final MdfeCabecalhoRepository mdfeRepository;
    private final EmissorCte emissor;
    private final FiscalMapper mapper;

    @Transactional(readOnly = true)
    public Page<CteCabecalhoResponse> listar(Pageable pageable) {
        Page<CteCabecalho> pagina = repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, CteCabecalho::getId, ids -> {
                    repository.buscarComDocumentos(ids); // hidrata a 2ª coleção no mesmo contexto
                    return repository.buscarComComponentes(ids);
                }, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public CteCabecalhoResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    /**
     * Compõe o CT-e (RASCUNHO) a partir da Venda + seu Frete — não chama o ACBr Monitor
     * ainda (isso só acontece em {@link #emitir}).
     */
    @Transactional
    public CteCabecalhoResponse gerarDeVenda(Long vendaId, GerarCteDeVendaRequest request) {
        if (repository.existsByVendaId(vendaId)) {
            throw new ConflictException(FiscalErrorCode.VENDA_JA_TEM_CTE);
        }
        if (request.tomador() != TipoTomadorCte.REMETENTE && request.tomador() != TipoTomadorCte.DESTINATARIO) {
            throw new BusinessException(FiscalErrorCode.TOMADOR_NAO_SUPORTADO);
        }

        VendaClienteDTO venda = vendaClient.buscarVenda(vendaId);
        if (!"CONFIRMADA".equals(venda.situacao())) {
            throw new BusinessException(FiscalErrorCode.VENDA_SITUACAO_INVALIDA_PARA_CTE);
        }

        VendaFreteClienteDTO frete = vendaClient.buscarFrete(vendaId);
        if (frete == null) {
            throw new BusinessException(FiscalErrorCode.VENDA_SEM_FRETE);
        }
        if (frete.transportadoraId() == null) {
            throw new BusinessException(FiscalErrorCode.FRETE_SEM_TRANSPORTADORA);
        }

        // Validação de existência por efeito colateral (mesmo padrão de NotaFiscalEletronicaService).
        cadastroClient.buscarCliente(venda.clienteId());
        cadastroClient.buscarTransportadora(frete.transportadoraId());
        EmpresaConfiguracaoFiscalDTO configFiscal = cadastroClient.reservarProximoNumeroCte(venda.empresaId());

        BigDecimal aliquotaIcms = request.aliquotaIcms();
        BigDecimal baseCalculoIcms = aliquotaIcms != null ? request.valorTotalServico() : null;
        BigDecimal valorIcms = aliquotaIcms != null
                ? request.valorTotalServico().multiply(aliquotaIcms).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                : null;

        CteCabecalho cte = CteCabecalho.builder()
                .vendaId(venda.id())
                .empresaId(venda.empresaId())
                .clienteId(venda.clienteId())
                .transportadoraId(frete.transportadoraId())
                .serie(configFiscal.serieCte())
                .numero(configFiscal.proximoNumeroCte())
                .ambiente("PRODUCAO".equalsIgnoreCase(configFiscal.ambienteFiscal()) ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO)
                .tomador(request.tomador())
                .produtoPredominante(request.produtoPredominante())
                .observacoesGerais(request.observacoesGerais())
                .indicadorLotacao(request.indicadorLotacao() != null ? request.indicadorLotacao() : "0")
                .dataPrevistaEntrega(request.dataPrevistaEntrega())
                .ciot(request.ciot())
                .placa(frete.placa())
                .ufPlaca(frete.ufPlaca())
                .pesoBruto(frete.pesoBruto())
                .quantidadeVolume(frete.quantidadeVolume())
                .valorTotalServico(request.valorTotalServico())
                .valorReceber(request.valorTotalServico())
                .valorTotalCarga(venda.valorTotal())
                .baseCalculoIcms(baseCalculoIcms)
                .aliquotaIcms(aliquotaIcms)
                .valorIcms(valorIcms)
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();

        if (request.componentes() != null) {
            request.componentes().forEach(c -> cte.getComponentes().add(
                    CteComponente.builder().cteCabecalho(cte).nome(c.nome()).valor(c.valor()).build()));
        }

        documentosDe(vendaId, request).forEach(d -> {
            d.setCteCabecalho(cte);
            cte.getDocumentos().add(d);
        });

        return mapper.toResponse(repository.save(cte));
    }

    /** Documentos informados; sem nenhum, a NF-e AUTORIZADA da própria venda (a carga que o frete transporta). */
    private List<CteDocumentoTransportado> documentosDe(Long vendaId, GerarCteDeVendaRequest request) {
        if (request.documentos() != null && !request.documentos().isEmpty()) {
            return request.documentos().stream().map(this::documento).toList();
        }
        return nfeRepository.findFirstByVendaIdAndSituacao(vendaId, SituacaoNotaFiscal.AUTORIZADA)
                .map(NotaFiscalEletronica::getChaveAcesso)
                .filter(chave -> chave != null && !chave.isBlank())
                .map(chave -> List.of(CteDocumentoTransportado.builder().tipo(TipoDocumentoTransportado.NFE).chaveNfe(chave).build()))
                .orElse(List.of());
    }

    private CteDocumentoTransportado documento(GerarCteDocumentoRequest r) {
        boolean nfe = r.tipo() == TipoDocumentoTransportado.NFE;
        if (nfe && (r.chaveNfe() == null || r.chaveNfe().isBlank())) {
            throw new BusinessException(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO, "NF-e transportada exige chaveNfe");
        }
        if (!nfe && (r.tipoDocumento() == null || r.tipoDocumento().isBlank())) {
            throw new BusinessException(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO, "Documento 'outros' exige tipoDocumento");
        }
        if (!nfe && "99".equals(r.tipoDocumento()) && (r.descricao() == null || r.descricao().isBlank())) {
            throw new BusinessException(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO, "Documento tipo 99 exige descrição");
        }
        return CteDocumentoTransportado.builder().tipo(r.tipo())
                .chaveNfe(nfe ? r.chaveNfe() : null)
                .tipoDocumento(nfe ? null : r.tipoDocumento())
                .descricao(r.descricao()).numero(r.numero()).valor(r.valor()).dataEmissao(r.dataEmissao())
                .build();
    }

    /**
     * Transmite o CT-e pelo {@link EmissorCte} (SEFAZ direto por padrão; ACBr como fallback por propriedade). A trava
     * somente-homologação é aplicada pelo emissor antes de qualquer trabalho. Falha de comunicação deixa o CT-e em
     * {@code ERRO} (retransmissível: a data de emissão é mantida e a chave se repete).
     */
    @Transactional
    public CteCabecalhoResponse emitir(Long id) {
        repository.buscarParaAtualizar(id); // segundo clique espera e encontra a nova situação
        CteCabecalho cte = buscarEntidade(id);
        if (cte.getSituacao() != SituacaoNotaFiscal.RASCUNHO && cte.getSituacao() != SituacaoNotaFiscal.ERRO) {
            throw new ConflictException(FiscalErrorCode.NOTA_FISCAL_SITUACAO_INVALIDA);
        }

        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(cte.getEmpresaId());
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(cte.getEmpresaId());
        ClienteFiscalDTO destinatario = cadastroClient.buscarCliente(cte.getClienteId());
        ClienteFiscalDTO transportadora = cadastroClient.buscarTransportadora(cte.getTransportadoraId());

        // Em ERRO a data é mantida: a mesma chave faz a SEFAZ responder duplicidade, reconciliada por consulta.
        if (cte.getSituacao() != SituacaoNotaFiscal.ERRO || cte.getDataEmissao() == null) {
            cte.setDataEmissao(Instant.now());
        }
        cte.setSituacao(SituacaoNotaFiscal.ENVIADA);
        RetornoCte retorno;
        try {
            retorno = emissor.autorizar(cte, emitente, destinatario, transportadora, configuracao);
        } catch (FalhaComunicacaoSefazException ex) {
            cte.setSituacao(SituacaoNotaFiscal.ERRO);
            cte.setMensagemSefaz(truncar(ex.getMessage(), 500));
            return mapper.toResponse(cte);
        }
        if (retorno.resultado() == RetornoCte.Resultado.REJEITADO) {
            cte.setSituacao(SituacaoNotaFiscal.REJEITADA);
            cte.setMensagemSefaz(truncar(retorno.codigoStatus() != null ? retorno.codigoStatus() + " - " + retorno.motivo() : retorno.motivo(), 500));
            return mapper.toResponse(cte);
        }
        cte.setSituacao(SituacaoNotaFiscal.AUTORIZADA);
        cte.setChaveAcesso(retorno.chaveAcesso());
        cte.setProtocoloAutorizacao(retorno.protocolo());
        cte.setMensagemSefaz("Autorizado.");
        return mapper.toResponse(cte);
    }

    /**
     * Evento de Cancelamento (110111). Só CT-e AUTORIZADA, em até 7 dias da autorização e sem MDF-e ativo vinculado
     * (cancele o manifesto antes). Rejeição vira 422 e falha de comunicação 502; nos dois casos a situação não muda.
     */
    @Transactional
    public CteCabecalhoResponse cancelar(Long id, CancelarCteRequest request) {
        repository.buscarParaAtualizar(id); // segundo clique espera e encontra a nova situação
        CteCabecalho cte = buscarEntidade(id);
        if (cte.getSituacao() != SituacaoNotaFiscal.AUTORIZADA) {
            throw new ConflictException(FiscalErrorCode.CTE_EVENTO_SITUACAO_INVALIDA,
                    "CT-e #" + id + " está " + cte.getSituacao() + " — o cancelamento só vale para CT-e AUTORIZADA");
        }
        if (cte.getDataEmissao() == null || cte.getDataEmissao().plus(Duration.ofDays(7)).isBefore(Instant.now())) {
            throw new BusinessException(FiscalErrorCode.CTE_PRAZO_CANCELAMENTO_EXPIRADO);
        }
        if (!mdfeRepository.buscarCteIdsJaVinculados(List.of(id)).isEmpty()) {
            throw new ConflictException(FiscalErrorCode.CTE_VINCULADO_A_MDFE);
        }
        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(cte.getEmpresaId());
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(cte.getEmpresaId());

        cte.setJustificativaCancelamento(request.justificativa().strip());
        RetornoEventoSefaz retorno;
        try {
            retorno = emissor.cancelar(cte, emitente, configuracao);
        } catch (FalhaComunicacaoSefazException ex) {
            throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ, ex.getMessage());
        }
        if (!retorno.homologado()) {
            throw new BusinessException(FiscalErrorCode.SEFAZ_REJEITOU_DOCUMENTO,
                    truncar(retorno.motivo() != null ? "SEFAZ: " + retorno.motivo() : "Evento não registrado pela SEFAZ", 500));
        }
        cte.setDataCancelamento(Instant.now());
        cte.setProtocoloCancelamento(truncar(retorno.protocolo(), 30));
        cte.setMensagemSefaz(truncar(retorno.motivo(), 500));
        cte.setSituacao(SituacaoNotaFiscal.CANCELADA);
        return mapper.toResponse(cte);
    }

    private String truncar(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }

    CteCabecalho buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("CT-e", id));
    }
}
