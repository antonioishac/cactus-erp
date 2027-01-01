package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EnderecoClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.CancelarMdfeRequest;
import br.com.cactusdigital.erp.fiscal.dto.CteDisponivelMdfeResponse;
import br.com.cactusdigital.erp.fiscal.dto.EncerrarMdfeRequest;
import br.com.cactusdigital.erp.fiscal.dto.GerarMdfeRequest;
import br.com.cactusdigital.erp.fiscal.entity.TipoTomadorCte;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import java.time.ZoneId;
import java.util.stream.Collectors;
import java.time.Duration;
import br.com.cactusdigital.erp.fiscal.dto.MdfeCabecalhoResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.MdfeDocumentoVinculado;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.CteCabecalhoRepository;
import br.com.cactusdigital.erp.fiscal.repository.MdfeCabecalhoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import br.com.cactusdigital.erp.fiscal.sefaz.EmissorMdfe;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoEventoSefaz;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoMdfe;
import java.util.EnumSet;
import java.util.function.Consumer;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compõe e emite um MDF-e (modelo 58) agrupando N {@link CteCabecalho} já {@code AUTORIZADA}
 * da mesma empresa. Mesma máquina de estados de {@code CteCabecalhoService}: {@code RASCUNHO}
 * → (emitir) → {@code ENVIADA} → {@code AUTORIZADA}/{@code REJEITADA} ou {@code ERRO}.
 * <p>
 * <b>Numeração reservada por último</b>: toda validação (local e cross-serviço) roda antes de
 * {@code reservarProximoNumeroMdfe}, e o único passo depois dela é o {@code save} local — então
 * o número só "queima" se o próprio banco do fiscal-service falhar no commit. Por isso não usa o
 * {@code SagaOrchestrator} (diferente de NF-e, onde há chamadas remotas DEPOIS da reserva).
 * <p>
 * Encerramento ({@code MDFE.EncerrarMDFe}) e cancelamento ficam fora de escopo — ver Javadoc de
 * {@link MdfeCabecalho}.
 */
@Service
@RequiredArgsConstructor
public class MdfeCabecalhoService {

    private final MdfeCabecalhoRepository repository;
    private final CteCabecalhoRepository cteRepository;
    private final CadastroClient cadastroClient;
    private final EmissorMdfe emissor;
    private final FiscalMapper mapper;
    private final Transmissoes transmissoes;

    @Transactional(readOnly = true)
    public Page<MdfeCabecalhoResponse> listar(Pageable pageable) {
        Page<MdfeCabecalho> pagina = repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, MdfeCabecalho::getId, repository::buscarComDocumentos, mapper::toResponse);
    }

    /** Seletor da tela de geração — a mesma regra que {@link #gerar} valida, aplicada no banco. */
    @Transactional(readOnly = true)
    public List<CteDisponivelMdfeResponse> listarCtesDisponiveis(Long empresaId) {
        return cteRepository.buscarDisponiveisParaMdfe(empresaId);
    }

    @Transactional(readOnly = true)
    public MdfeCabecalhoResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarComDocumentos(id));
    }

    public MdfeCabecalhoResponse gerar(GerarMdfeRequest request) {
        if (new HashSet<>(request.cteIds()).size() != request.cteIds().size()) {
            throw new BusinessException(FiscalErrorCode.MDFE_CTE_DUPLICADO_NA_REQUISICAO);
        }
        List<CteCabecalho> ctes = cteRepository.findAllById(request.cteIds());
        if (ctes.size() != request.cteIds().size()) {
            Long ausente = request.cteIds().stream()
                    .filter(id -> ctes.stream().noneMatch(c -> c.getId().equals(id)))
                    .findFirst().orElseThrow();
            throw NotFoundException.of("CT-e", ausente);
        }
        for (CteCabecalho cte : ctes) {
            Transmissoes.exigirLivre(cte); // cancelamento em andamento
            if (cte.getSituacao() != SituacaoNotaFiscal.AUTORIZADA) {
                throw new BusinessException(FiscalErrorCode.MDFE_CTE_NAO_AUTORIZADO,
                        "CT-e #" + cte.getId() + " está " + cte.getSituacao() + " — precisa estar AUTORIZADA");
            }
            if (!cte.getEmpresaId().equals(request.empresaId())) {
                throw new BusinessException(FiscalErrorCode.MDFE_CTE_DE_OUTRA_EMPRESA,
                        "CT-e #" + cte.getId() + " é da empresa #" + cte.getEmpresaId()
                                + ", mas o MDF-e foi pedido para a empresa #" + request.empresaId());
            }
        }
        List<Long> jaVinculados = repository.buscarCteIdsJaVinculados(request.cteIds());
        if (!jaVinculados.isEmpty()) {
            throw new ConflictException(FiscalErrorCode.MDFE_CTE_JA_VINCULADO,
                    "CT-e já vinculado(s) a outro MDF-e: " + jaVinculados);
        }

        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(request.empresaId());
        if (emitente.uf() == null || emitente.codigoIbgeMunicipio() == null) {
            throw new BusinessException(FiscalErrorCode.MDFE_EMITENTE_SEM_ENDERECO);
        }
        Map<Long, ClienteFiscalDTO> clientes = new HashMap<>();
        Map<Long, EnderecoClienteDTO> enderecoPorCliente = new HashMap<>();
        for (CteCabecalho cte : ctes) {
            EnderecoClienteDTO endereco = enderecoPorCliente.computeIfAbsent(cte.getClienteId(),
                    id -> enderecoDescarga(clientes.computeIfAbsent(id, cadastroClient::buscarCliente)));
            if (endereco == null || endereco.codigoIbgeMunicipio() == null) {
                throw new BusinessException(FiscalErrorCode.MDFE_DESTINATARIO_SEM_ENDERECO,
                        "Destinatário (cliente #" + cte.getClienteId() + ") do CT-e #" + cte.getId() + " sem município IBGE");
            }
            if (!Objects.equals(endereco.uf(), emitente.uf())) {
                throw new BusinessException(FiscalErrorCode.MDFE_VIAGEM_INTERESTADUAL_NAO_SUPORTADA,
                        "CT-e #" + cte.getId() + " tem destino em " + endereco.uf() + ", emitente em " + emitente.uf());
            }
        }

        // Tudo que a SEFAZ exige é conferido antes de reservar o número.
        String rntrc = rntrc(request, ctes.get(0));
        String contratantes = ctes.stream().map(c -> documentoTomador(c, emitente, clientes))
                .distinct().collect(Collectors.joining(","));
        boolean lotacao = ctes.size() == 1;
        String cepCarregamento = null;
        String cepDescarga = null;
        GerarMdfeRequest.Pagamento pagamento = request.pagamento();
        if (lotacao) {
            cepCarregamento = digitos(emitente.cep());
            cepDescarga = digitos(enderecoPorCliente.get(ctes.get(0).getClienteId()).cep());
            exigirLotacao(request, cepCarregamento, cepDescarga);
        }

        EmpresaConfiguracaoFiscalDTO configFiscal = cadastroClient.reservarProximoNumeroMdfe(request.empresaId());

        MdfeCabecalho mdfe = MdfeCabecalho.builder()
                .empresaId(request.empresaId())
                .serie(configFiscal.serieMdfe())
                .numero(configFiscal.proximoNumeroMdfe())
                .ambiente("PRODUCAO".equalsIgnoreCase(configFiscal.ambienteFiscal()) ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO)
                .uf(emitente.uf())
                .rntrc(rntrc)
                .seguroResponsavel(request.seguro().responsavel().name())
                .seguradoraNome(request.seguro().seguradoraNome().strip())
                .seguradoraCnpj(request.seguro().seguradoraCnpj())
                .seguroApolice(request.seguro().apolice().strip())
                .seguroAverbacao(request.seguro().averbacao().strip())
                .tipoCarga(request.produto().tipoCarga())
                .produtoPredominante(request.produto().descricao().strip())
                .produtoNcm(request.produto().ncm())
                .ciot(request.ciot())
                .ciotDocumento(request.ciotResponsavelDocumento() != null ? request.ciotResponsavelDocumento() : digitos(emitente.cnpj()))
                .contratanteDocumentos(contratantes)
                .cepCarregamento(cepCarregamento)
                .cepDescarga(cepDescarga)
                .valorFrete(lotacao ? ctes.get(0).getValorTotalServico().setScale(2, RoundingMode.HALF_UP) : null)
                .pagamentoPix(lotacao ? pagamento.pix() : null)
                .pagamentoBanco(lotacao ? pagamento.banco() : null)
                .pagamentoAgencia(lotacao ? pagamento.agencia() : null)
                .pagamentoIpef(lotacao ? pagamento.ipefCnpj() : null)
                .veiculoPlaca(request.veiculoPlaca())
                .veiculoUf(request.veiculoUf() != null ? request.veiculoUf() : emitente.uf())
                .veiculoRenavam(request.veiculoRenavam())
                .veiculoTaraKg(request.veiculoTaraKg())
                .veiculoCapacidadeKg(request.veiculoCapacidadeKg())
                .tipoRodado(request.tipoRodado() != null ? request.tipoRodado() : "06")
                .tipoCarroceria(request.tipoCarroceria() != null ? request.tipoCarroceria() : "02")
                .condutorNome(request.condutorNome())
                .condutorCpf(request.condutorCpf())
                .municipioCarregamentoCodigoIbge(emitente.codigoIbgeMunicipio())
                .municipioCarregamentoNome(emitente.municipio())
                .dataInicioViagem(request.dataInicioViagem() != null ? request.dataInicioViagem() : LocalDate.now())
                .valorTotalCarga(somar(ctes, CteCabecalho::getValorTotalCarga))
                .pesoBrutoTotal(somar(ctes, CteCabecalho::getPesoBruto))
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();

        // Ordem do request preservada (findAllById não garante ordem).
        for (Long cteId : request.cteIds()) {
            CteCabecalho cte = ctes.stream().filter(c -> c.getId().equals(cteId)).findFirst().orElseThrow();
            EnderecoClienteDTO endereco = enderecoPorCliente.get(cte.getClienteId());
            mdfe.getDocumentos().add(MdfeDocumentoVinculado.builder()
                    .mdfeCabecalho(mdfe)
                    .cteCabecalho(cte)
                    .municipioDescargaCodigoIbge(endereco.codigoIbgeMunicipio())
                    .municipioDescargaNome(endereco.municipio())
                    .build());
        }
        return mapper.toResponse(repository.save(mdfe));
    }

    /**
     * Transmite o MDF-e pelo {@link EmissorMdfe} (SEFAZ direto por padrão; ACBr como fallback por propriedade). A trava
     * somente-homologação é aplicada pelo emissor antes de qualquer trabalho. Falha de comunicação deixa o MDF-e em
     * {@code ERRO} (retransmissível: a data de emissão é mantida e a chave se repete).
     */
    public MdfeCabecalhoResponse emitir(Long id) {
        MdfeCabecalho emitido = transmissoes.emitir(() -> travar(id),
                EnumSet.of(SituacaoNotaFiscal.RASCUNHO, SituacaoNotaFiscal.ERRO, SituacaoNotaFiscal.REJEITADA), repository::save, mdfe -> {
                    EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(mdfe.getEmpresaId());
                    EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(mdfe.getEmpresaId());
                    return () -> transmitir(mdfe, emitente, configuracao);
                });
        return mapper.toResponse(emitido);
    }

    private Consumer<MdfeCabecalho> transmitir(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente,
            EmpresaConfiguracaoFiscalDTO configuracao) {
        RetornoMdfe retorno;
        try {
            retorno = emissor.autorizar(mdfe, emitente, configuracao);
        } catch (FalhaComunicacaoSefazException ex) {
            return atual -> {
                atual.setSituacao(SituacaoNotaFiscal.ERRO);
                atual.setMensagemSefaz(truncar(ex.getMessage(), 500));
            };
        }
        return atual -> {
            if (retorno.resultado() == RetornoMdfe.Resultado.REJEITADO) {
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
     * Exclui um MDF-e que a SEFAZ nunca autorizou (rascunho ou rejeitado), liberando os CT-e para um novo manifesto.
     * {@code ERRO} fica de fora: pode ter sido autorizado sem a resposta chegar (retransmitir reconcilia).
     */
    @Transactional
    public void excluir(Long id) {
        MdfeCabecalho mdfe = travar(id);
        Transmissoes.exigirLivre(mdfe);
        if (mdfe.getSituacao() != SituacaoNotaFiscal.RASCUNHO && mdfe.getSituacao() != SituacaoNotaFiscal.REJEITADA) {
            throw new ConflictException(FiscalErrorCode.MDFE_EVENTO_SITUACAO_INVALIDA,
                    "MDF-e #" + id + " está " + mdfe.getSituacao() + " — só RASCUNHO ou REJEITADA pode ser excluído");
        }
        repository.delete(mdfe);
    }

    private MdfeCabecalho travar(Long id) {
        repository.buscarParaAtualizar(id);
        return buscarComDocumentos(id);
    }

    /**
     * Registra o evento de Encerramento (110112) — legalmente obrigatório ao fim da viagem; um MDF-e
     * aberto impede novos manifestos do mesmo veículo/UF na SEFAZ. Diferente de {@link #emitir}, falha
     * aqui NUNCA muda a situação: o MDF-e continua {@code AUTORIZADA} (o documento em si segue válido) e
     * o erro volta ao chamador — rejeição da SEFAZ como 422, falha de comunicação como 502.
     */
    public MdfeCabecalhoResponse encerrar(Long id, EncerrarMdfeRequest request) {
        MdfeCabecalho encerrado = transmissoes.evento(() -> travar(id), this::exigirAutorizada, mdfe -> {
            EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(mdfe.getEmpresaId());

            LocalDate data = request != null && request.dataEncerramento() != null ? request.dataEncerramento() : LocalDate.now();
            if (data.isAfter(LocalDate.now())
                    || (mdfe.getDataInicioViagem() != null && data.isBefore(mdfe.getDataInicioViagem()))
                    // rejeição 615: nunca antes da emissão
                    || (mdfe.getDataEmissao() != null
                            && data.isBefore(mdfe.getDataEmissao().atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate()))) {
                throw new BusinessException(FiscalErrorCode.MDFE_DATA_ENCERRAMENTO_INVALIDA);
            }
            Integer municipio = request != null && request.municipioCodigoIbge() != null
                    ? request.municipioCodigoIbge()
                    : mdfe.getDocumentos().get(mdfe.getDocumentos().size() - 1).getMunicipioDescargaCodigoIbge();

            // rejeição 614: o município precisa ser da UF informada no evento
            if (municipio / 100000 != Integer.parseInt(DFUnidadeFederativa.valueOfCodigo(mdfe.getUf()).getCodigoIbge())) {
                throw new BusinessException(FiscalErrorCode.MDFE_MUNICIPIO_ENCERRAMENTO_INVALIDO);
            }

            mdfe.setDataEncerramento(data);
            mdfe.setMunicipioEncerramentoCodigoIbge(municipio);
            RetornoEventoSefaz retorno = enviarEvento(() -> emissor.encerrar(mdfe, cadastroClient.buscarEmpresa(mdfe.getEmpresaId()), configuracao));

            return atual -> {
                atual.setDataEncerramento(data);
                atual.setMunicipioEncerramentoCodigoIbge(municipio);
                atual.setProtocoloEncerramento(truncar(retorno.protocolo(), 30));
                atual.setMensagemSefaz(truncar(retorno.motivo(), 500));
                atual.setSituacao(SituacaoNotaFiscal.ENCERRADA);
            };
        });
        return mapper.toResponse(encerrado);
    }

    /**
     * Registra o evento de Cancelamento (110111). Só em até 24h da autorização e antes do encerramento
     * (regra da SEFAZ; depois disso o caminho é encerrar). O cancelamento libera os CT-e do manifesto pra
     * um novo MDF-e (ver {@code MdfeCabecalhoRepository#buscarCteIdsJaVinculados}). Falha não muda a
     * situação, mesmo critério de {@link #encerrar}.
     */
    public MdfeCabecalhoResponse cancelar(Long id, CancelarMdfeRequest request) {
        String justificativa = request.justificativa().strip();
        MdfeCabecalho cancelado = transmissoes.evento(() -> travar(id), this::exigirAutorizada, mdfe -> {
            EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(mdfe.getEmpresaId());
            if (mdfe.getDataEmissao() == null || mdfe.getDataEmissao().plus(Duration.ofHours(24)).isBefore(Instant.now())) {
                throw new BusinessException(FiscalErrorCode.MDFE_PRAZO_CANCELAMENTO_EXPIRADO);
            }

            mdfe.setJustificativaCancelamento(justificativa);
            RetornoEventoSefaz retorno = enviarEvento(() -> emissor.cancelar(mdfe, cadastroClient.buscarEmpresa(mdfe.getEmpresaId()), configuracao));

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

    private void exigirAutorizada(MdfeCabecalho mdfe) {
        if (mdfe.getSituacao() != SituacaoNotaFiscal.AUTORIZADA) {
            throw new ConflictException(FiscalErrorCode.MDFE_EVENTO_SITUACAO_INVALIDA,
                    "MDF-e #" + mdfe.getId() + " está " + mdfe.getSituacao() + " — eventos só em MDF-e AUTORIZADA");
        }
    }

    /**
     * Evento só vale quando a SEFAZ o registrou (cStat 135). Rejeição vira 422 e falha de comunicação 502; nos dois
     * casos a situação do MDF-e não muda.
     */
    private RetornoEventoSefaz enviarEvento(java.util.function.Supplier<RetornoEventoSefaz> chamada) {
        RetornoEventoSefaz retorno;
        try {
            retorno = chamada.get();
        } catch (FalhaComunicacaoSefazException ex) {
            throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ, ex.getMessage());
        }
        if (!retorno.homologado()) {
            throw new BusinessException(FiscalErrorCode.SEFAZ_REJEITOU_DOCUMENTO,
                    truncar(retorno.motivo() != null ? "SEFAZ: " + retorno.motivo() : "Evento não registrado pela SEFAZ", 500));
        }
        return retorno;
    }

    private static EnderecoClienteDTO enderecoDescarga(ClienteFiscalDTO cliente) {
        return cliente.enderecos() != null && !cliente.enderecos().isEmpty() ? cliente.enderecos().get(0) : null;
    }

    private String rntrc(GerarMdfeRequest request, CteCabecalho primeiro) {
        String rntrc = request.rntrc() != null && !request.rntrc().isBlank() ? request.rntrc() : primeiro.getRntrc();
        if (rntrc == null || rntrc.isBlank()) {
            ClienteFiscalDTO transportadora = cadastroClient.buscarTransportadora(primeiro.getTransportadoraId());
            rntrc = transportadora != null ? transportadora.rntrc() : null;
        }
        if (rntrc == null || !rntrc.matches("\\d{8}")) {
            throw new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS, "RNTRC de 8 dígitos não informado");
        }
        return rntrc;
    }

    /** infContratante: quem contratou o transporte é o tomador de cada CT-e. */
    private String documentoTomador(CteCabecalho cte, EmpresaFiscalDTO emitente, Map<Long, ClienteFiscalDTO> clientes) {
        Long clienteId = switch (cte.getTomador()) {
            case REMETENTE -> null;
            case DESTINATARIO -> cte.getClienteId();
            case EXPEDIDOR -> cte.getExpedidorClienteId();
            case RECEBEDOR -> cte.getRecebedorClienteId();
            case OUTROS -> cte.getTomadorClienteId();
        };
        String documento = digitos(cte.getTomador() == TipoTomadorCte.REMETENTE ? emitente.cnpj()
                : clientes.computeIfAbsent(clienteId, cadastroClient::buscarCliente).documento());
        if (documento == null || documento.length() != 11 && documento.length() != 14) {
            throw new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS,
                    "Tomador do CT-e #" + cte.getId() + " sem CNPJ/CPF");
        }
        return documento;
    }

    private static void exigirLotacao(GerarMdfeRequest request, String cepCarregamento, String cepDescarga) {
        GerarMdfeRequest.Pagamento p = request.pagamento();
        boolean conta = p != null && (temTexto(p.pix()) || temTexto(p.ipefCnpj()) || temTexto(p.banco()) && temTexto(p.agencia()));
        String falta = request.produto().ncm() == null ? "NCM do produto predominante"
                : !conta ? "dados de pagamento do frete (PIX, banco e agência, ou CNPJ da IPEF)"
                : cepCarregamento == null || cepCarregamento.length() != 8 ? "CEP do emitente"
                : cepDescarga == null || cepDescarga.length() != 8 ? "CEP do destinatário" : null;
        if (falta != null) {
            throw new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS,
                    "MDF-e com um único CT-e é carga lotação: falta " + falta);
        }
    }

    private static boolean temTexto(String valor) {
        return valor != null && !valor.isBlank();
    }

    private static String digitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }

    private BigDecimal somar(List<CteCabecalho> ctes, java.util.function.Function<CteCabecalho, BigDecimal> campo) {
        return ctes.stream().map(campo).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private MdfeCabecalho buscarComDocumentos(Long id) {
        return repository.buscarComDocumentos(List.of(id)).stream().findFirst()
                .orElseThrow(() -> NotFoundException.of("MDF-e", id));
    }

    private String truncar(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }
}
