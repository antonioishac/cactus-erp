package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.sefaz.ParticipantesCte;
import br.com.cactusdigital.erp.fiscal.entity.CteDuplicata;
import br.com.cactusdigital.erp.fiscal.dto.GerarCteCobrancaRequest;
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
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
import br.com.cactusdigital.erp.fiscal.sefaz.CteDocumentoBuilder;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import br.com.cactusdigital.erp.fiscal.sefaz.EmissorCte;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoCte;
import java.util.EnumSet;
import java.util.function.Consumer;
import org.hibernate.Hibernate;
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
 * do que está fora de escopo nesta fase (modais não-rodoviários, carga perigosa, vínculo com NF-e transportada).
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
    private final Transmissoes transmissoes;

    @Transactional(readOnly = true)
    public Page<CteCabecalhoResponse> listar(Pageable pageable) {
        Page<CteCabecalho> pagina = repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, CteCabecalho::getId, ids -> {
                    repository.buscarComDocumentos(ids); // hidrata a 2ª coleção no mesmo contexto
                    repository.buscarComDuplicatas(ids);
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
    public CteCabecalhoResponse gerarDeVenda(Long vendaId, GerarCteDeVendaRequest request) {
        if (repository.existsByVendaId(vendaId)) {
            throw new ConflictException(FiscalErrorCode.VENDA_JA_TEM_CTE);
        }
        validarParticipantes(request);
        validarCobranca(request.cobranca());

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
        ClienteFiscalDTO destinatario = cadastroClient.buscarCliente(venda.clienteId());
        ClienteFiscalDTO transportadoraFrete = cadastroClient.buscarTransportadora(frete.transportadoraId());
        ParticipantesCte participantes = new ParticipantesCte(participante(request.expedidorClienteId()),
                participante(request.recebedorClienteId()), participante(request.tomadorClienteId()));
        // DIFAL conferido antes de reservar o número: rascunho sem esses dados nunca emitiria.
        CteDocumentoBuilder.validarDifal(CteCabecalho.builder().tomador(request.tomador())
                        .expedidorClienteId(request.expedidorClienteId()).recebedorClienteId(request.recebedorClienteId())
                        .aliquotaIcms(request.aliquotaIcms()).aliquotaInternaUfFim(request.aliquotaInternaUfFim())
                        .percentualFcpUfFim(request.percentualFcpUfFim()).build(),
                cadastroClient.buscarEmpresa(venda.empresaId()), destinatario, participantes);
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
                .expedidorClienteId(request.expedidorClienteId())
                .recebedorClienteId(request.recebedorClienteId())
                .tomadorClienteId(request.tomadorClienteId())
                .produtoPredominante(request.produtoPredominante())
                .observacoesGerais(request.observacoesGerais())
                .indicadorLotacao(request.indicadorLotacao() != null ? request.indicadorLotacao() : "0")
                .dataPrevistaEntrega(request.dataPrevistaEntrega())
                .ciot(request.ciot())
                .rntrc(transportadoraFrete != null ? transportadoraFrete.rntrc() : null)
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
                .aliquotaInternaUfFim(request.aliquotaInternaUfFim())
                .percentualFcpUfFim(request.percentualFcpUfFim())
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

        GerarCteCobrancaRequest cobranca = request.cobranca();
        if (cobranca != null) {
            cte.setFaturaNumero(cobranca.numeroFatura());
            cte.setFaturaValorOriginal(cobranca.valorOriginal());
            cte.setFaturaValorDesconto(cobranca.valorDesconto());
            cobranca.duplicatas().forEach(d -> cte.getDuplicatas().add(CteDuplicata.builder().cteCabecalho(cte)
                    .numero(d.numero()).dataVencimento(d.dataVencimento()).valor(d.valor()).build()));
        }

        return mapper.toResponse(repository.save(cte));
    }

    private static void validarParticipantes(GerarCteDeVendaRequest r) {
        String falta = switch (r.tomador()) {
            case EXPEDIDOR -> r.expedidorClienteId() == null ? "expedidorClienteId" : null;
            case RECEBEDOR -> r.recebedorClienteId() == null ? "recebedorClienteId" : null;
            case OUTROS -> r.tomadorClienteId() == null ? "tomadorClienteId" : null;
            default -> null;
        };
        if (falta != null) {
            throw new BusinessException(FiscalErrorCode.CTE_PARTICIPANTE_INVALIDO, "Tomador " + r.tomador() + " exige " + falta);
        }
        if (r.tomador() != TipoTomadorCte.OUTROS && r.tomadorClienteId() != null) {
            throw new BusinessException(FiscalErrorCode.CTE_PARTICIPANTE_INVALIDO, "tomadorClienteId só vale com tomador OUTROS");
        }
    }

    private static void validarCobranca(GerarCteCobrancaRequest cobranca) {
        if (cobranca == null) {
            return;
        }
        BigDecimal desconto = cobranca.valorDesconto() != null ? cobranca.valorDesconto() : BigDecimal.ZERO;
        BigDecimal liquido = cobranca.valorOriginal().subtract(desconto);
        BigDecimal soma = cobranca.duplicatas().stream().map(GerarCteCobrancaRequest.Duplicata::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (liquido.signum() <= 0 || soma.compareTo(liquido) != 0) {
            throw new BusinessException(FiscalErrorCode.CTE_COBRANCA_INVALIDA,
                    "Duplicatas somam " + soma.toPlainString() + " e o valor líquido da fatura é " + liquido.toPlainString());
        }
    }

    private ClienteFiscalDTO participante(Long clienteId) {
        return clienteId == null ? null : cadastroClient.buscarCliente(clienteId);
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
    public CteCabecalhoResponse emitir(Long id) {
        CteCabecalho emitido = transmissoes.emitir(() -> travar(id),
                EnumSet.of(SituacaoNotaFiscal.RASCUNHO, SituacaoNotaFiscal.ERRO, SituacaoNotaFiscal.REJEITADA), repository::save, cte -> {
                    EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(cte.getEmpresaId());
                    EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(cte.getEmpresaId());
                    ClienteFiscalDTO destinatario = cadastroClient.buscarCliente(cte.getClienteId());
                    ClienteFiscalDTO transportadora = cadastroClient.buscarTransportadora(cte.getTransportadoraId());
                    ParticipantesCte participantes = new ParticipantesCte(participante(cte.getExpedidorClienteId()),
                            participante(cte.getRecebedorClienteId()), participante(cte.getTomadorClienteId()));
                    if (emitente.crt() == null || "3".equals(emitente.crt())) {
                        cte.setAliquotasIbsCbs(aliquotasIbsCbs(cte));
                    }
                    return () -> transmitir(cte, emitente, destinatario, transportadora, configuracao, participantes);
                });
        return mapper.toResponse(emitido);
    }

    private Consumer<CteCabecalho> transmitir(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario,
            ClienteFiscalDTO transportadora, EmpresaConfiguracaoFiscalDTO configuracao, ParticipantesCte participantes) {
        RetornoCte retorno;
        try {
            retorno = emissor.autorizar(cte, emitente, destinatario, transportadora, configuracao, participantes);
        } catch (FalhaComunicacaoSefazException ex) {
            return atual -> {
                atual.setSituacao(SituacaoNotaFiscal.ERRO);
                atual.setMensagemSefaz(truncar(ex.getMessage(), 500));
            };
        }
        return atual -> {
            if (retorno.resultado() == RetornoCte.Resultado.REJEITADO) {
                atual.setSituacao(SituacaoNotaFiscal.REJEITADA);
                atual.setMensagemSefaz(truncar(retorno.codigoStatus() != null ? retorno.codigoStatus() + " - " + retorno.motivo() : retorno.motivo(), 500));
                return;
            }
            atual.setSituacao(SituacaoNotaFiscal.AUTORIZADA);
            atual.setChaveAcesso(retorno.chaveAcesso());
            atual.setProtocoloAutorizacao(retorno.protocolo());
            atual.setMensagemSefaz("Autorizado.");
        };
    }

    /**
     * Alíquotas do ano de emissão. Sem alíquota cadastrada, produção recusa; a homologação de 2027 usa os valores que a
     * própria SEFAZ manda informar nos testes (NT 2026.004: IBS 0,05% + 0,05% do art. 344 da LC 214/25 e, até sair a CBS de
     * 2027, a de 2026, 0,9%).
     */
    private AliquotaIbsCbsDTO aliquotasIbsCbs(CteCabecalho cte) {
        LocalDate data = LocalDate.ofInstant(cte.getDataEmissao(), ZoneId.of("America/Sao_Paulo"));
        try {
            return cadastroClient.buscarAliquotasIbsCbs(data);
        } catch (BusinessException ex) {
            if (cte.getAmbiente() != AmbienteFiscal.PRODUCAO && data.getYear() == 2027) {
                return new AliquotaIbsCbsDTO(2027, new BigDecimal("0.05"), new BigDecimal("0.05"), new BigDecimal("0.90"));
            }
            throw ex;
        }
    }

    /** Trava a linha e carrega o que é usado fora da transação. */
    private CteCabecalho travar(Long id) {
        repository.buscarParaAtualizar(id);
        CteCabecalho cte = buscarEntidade(id);
        Hibernate.initialize(cte.getDocumentos());
        Hibernate.initialize(cte.getComponentes());
        Hibernate.initialize(cte.getDuplicatas());
        return cte;
    }

    /**
     * Evento de Cancelamento (110111). Só CT-e AUTORIZADA, em até 7 dias da autorização e sem MDF-e ativo vinculado
     * (cancele o manifesto antes). Rejeição vira 422 e falha de comunicação 502; nos dois casos a situação não muda.
     */
    public CteCabecalhoResponse cancelar(Long id, CancelarCteRequest request) {
        String justificativa = request.justificativa().strip();
        CteCabecalho cancelado = transmissoes.evento(() -> travar(id), cte -> {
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
        }, cte -> {
            EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(cte.getEmpresaId());
            EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(cte.getEmpresaId());
            cte.setJustificativaCancelamento(justificativa);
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
            return atual -> {
                atual.setJustificativaCancelamento(justificativa);
                atual.setDataCancelamento(Instant.now());
                atual.setProtocoloCancelamento(truncar(retorno.protocolo(), 30));
                atual.setMensagemSefaz(truncar(retorno.motivo(), 500));
                atual.setSituacao(SituacaoNotaFiscal.CANCELADA);
            };
        });
        return mapper.toResponse(cancelado);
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
