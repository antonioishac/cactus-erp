package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.fiscal.AcbrMonitorClient;
import br.com.cactusdigital.erp.common.jpa.PaginatedFetchSupport;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.OsClient;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.OsAberturaClienteDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.OsItemClienteDTO;
import br.com.cactusdigital.erp.fiscal.dto.GerarNotaServicoRequest;
import br.com.cactusdigital.erp.fiscal.dto.NotaFiscalServicoResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.ListaServicoMunicipal;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalServico;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalServicoItem;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalServicoRepository;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import java.util.EnumSet;
import java.util.function.Consumer;
import org.hibernate.Hibernate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compõe e emite uma NFS-e a partir de uma {@code OsAbertura} (os-service, Fase 10) com
 * {@code orcamentoAprovado=true}. Só os itens {@code tipo=SERVICO} da OS entram na nota
 * — ver Javadoc de {@link br.com.cactusdigital.erp.fiscal.entity.NotaFiscalServico}.
 * <p>
 * <b>Emissão real (ver {@link #emitir}) tem confiança bem menor que
 * {@code NotaFiscalEletronicaService}</b> — ver Javadoc de {@link NfseIniBuilder} pro
 * porquê (a sequência de 2 comandos ACBr agora está confirmada por documentação oficial;
 * o que resta incerto é só o detalhamento de chaves do INI). Nunca chamado ao vivo nesta
 * sessão, mesma decisão de segurança da Fase 8 (ambiente com certificado de produção
 * configurado no ACBr Monitor local).
 */
@Service
@RequiredArgsConstructor
public class NotaFiscalServicoService {

    private final NotaFiscalServicoRepository repository;
    private final OsClient osClient;
    private final CadastroClient cadastroClient;
    private final ListaServicoMunicipalService listaServicoMunicipalService;
    private final TravaSomenteHomologacao travaHomologacao;
    private final AcbrMonitorClient acbrMonitorClient;
    private final NfseIniBuilder iniBuilder;
    private final FiscalMapper mapper;
    private final Transmissoes transmissoes;

    @Value("${cactus.acbr.host}")
    private String acbrHost;

    @Value("${cactus.acbr.porta}")
    private int acbrPorta;

    @Transactional(readOnly = true)
    public Page<NotaFiscalServicoResponse> listar(Pageable pageable) {
        Page<NotaFiscalServico> pagina = repository.findAll(pageable);
        return PaginatedFetchSupport.comColecoesCarregadas(
                pagina, NotaFiscalServico::getId, repository::buscarComItens, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public NotaFiscalServicoResponse buscarPorId(Long id) {
        return mapper.toResponse(buscarEntidade(id));
    }

    public NotaFiscalServicoResponse gerarDeOs(Long osAberturaId, GerarNotaServicoRequest request) {
        if (repository.existsByOsAberturaId(osAberturaId)) {
            throw new ConflictException(FiscalErrorCode.OS_JA_TEM_NOTA_SERVICO);
        }

        OsAberturaClienteDTO os = osClient.buscarOsAbertura(osAberturaId);
        if (!os.orcamentoAprovado()) {
            throw new BusinessException(FiscalErrorCode.OS_ORCAMENTO_NAO_APROVADO);
        }

        List<OsItemClienteDTO> itensServico = os.itens().stream()
                .filter(item -> "SERVICO".equals(item.tipo()))
                .toList();
        if (itensServico.isEmpty()) {
            throw new BusinessException(FiscalErrorCode.OS_SEM_ITEM_SERVICO);
        }

        // Validação de existência do cliente por efeito colateral (mesmo padrão de
        // NotaFiscalEletronicaService#gerarDeVenda).
        cadastroClient.buscarCliente(os.clienteId());
        EmpresaConfiguracaoFiscalDTO configFiscal = cadastroClient.buscarConfiguracaoFiscal(os.empresaId());
        ListaServicoMunicipal listaServico = listaServicoMunicipalService.buscarEntidade(request.listaServicoId());

        NotaFiscalServico nota = NotaFiscalServico.builder()
                .osAberturaId(osAberturaId)
                .empresaId(os.empresaId())
                .clienteId(os.clienteId())
                .competencia(request.competencia())
                .ambiente("PRODUCAO".equalsIgnoreCase(configFiscal.ambienteFiscal()) ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO)
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();

        BigDecimal totalServicos = BigDecimal.ZERO;
        BigDecimal totalIss = BigDecimal.ZERO;
        for (OsItemClienteDTO itemOs : itensServico) {
            BigDecimal aliquota = listaServico.getAliquotaIssPadrao();
            BigDecimal valorIss = aliquota != null
                    ? itemOs.valorTotal().multiply(aliquota).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                    : null;
            nota.getItens().add(NotaFiscalServicoItem.builder()
                    .notaFiscalServico(nota)
                    .listaServico(listaServico)
                    .discriminacao(itemOs.complemento())
                    .codigoTributacaoMunicipio(listaServico.getCodigoTributacaoMunicipio())
                    .valorServicos(itemOs.valorTotal())
                    .aliquotaIss(aliquota)
                    .valorIss(valorIss)
                    .build());
            totalServicos = totalServicos.add(itemOs.valorTotal());
            totalIss = totalIss.add(valorIss != null ? valorIss : BigDecimal.ZERO);
        }
        nota.setValorServicos(totalServicos);
        nota.setValorIss(totalIss);
        nota.setValorLiquido(totalServicos.subtract(totalIss));

        // por último: só consome um número depois que tudo o mais deu certo
        definirRps(nota, request, configFiscal);
        return mapper.toResponse(repository.save(nota));
    }

    /**
     * Número informado é usado como está (recusado se repetido). Em branco, reserva o próximo da série configurada na
     * empresa, pulando números que alguém já tenha digitado à mão.
     */
    private void definirRps(NotaFiscalServico nota, GerarNotaServicoRequest request, EmpresaConfiguracaoFiscalDTO config) {
        String serie = textoOuNulo(request.serieRps());
        String numero = textoOuNulo(request.numeroRps());
        if (numero != null) {
            if (repository.existsByEmpresaIdAndSerieRpsAndNumeroRps(nota.getEmpresaId(), serie, numero)) {
                throw new ConflictException(FiscalErrorCode.RPS_JA_USADO);
            }
        } else {
            if (config.serieNfse() == null || config.proximoNumeroNfse() == null
                    || (serie != null && !serie.equals(config.serieNfse()))) {
                throw new BusinessException(FiscalErrorCode.RPS_NUMERACAO_NAO_CONFIGURADA);
            }
            serie = config.serieNfse();
            int tentativas = 0;
            do {
                if (++tentativas > 50) {
                    throw new ConflictException(FiscalErrorCode.RPS_JA_USADO);
                }
                numero = String.valueOf(cadastroClient.reservarProximoNumeroNfse(nota.getEmpresaId()).proximoNumeroNfse());
            } while (repository.existsByEmpresaIdAndSerieRpsAndNumeroRps(nota.getEmpresaId(), serie, numero));
        }
        nota.setSerieRps(serie);
        nota.setNumeroRps(numero);
    }

    private static String textoOuNulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    /** Número de lote fixo — este serviço só forma lotes de 1 RPS por vez, nunca agrupa múltiplas notas. */
    private static final String NUMERO_LOTE = "1";

    /**
     * Monta e envia os 2 comandos ACBr do fluxo de NFS-e (ver Javadoc da classe/de
     * {@link NfseIniBuilder}): {@code NFSe.AdicionarRPS} adiciona o RPS ao lote,
     * {@code NFSe.EnviarLoteRPS} transmite o lote (modo síncrono — devolve o resultado da
     * autorização na mesma chamada, sem precisar de consulta de lote à parte). Se o
     * primeiro comando já falhar, o segundo nem é tentado (não faz sentido enviar um
     * lote que não recebeu RPS nenhum).
     */
    public NotaFiscalServicoResponse emitir(Long id) {
        NotaFiscalServico emitida = transmissoes.emitir(() -> {
            repository.buscarParaAtualizar(id);
            NotaFiscalServico nota = buscarEntidade(id);
            nota.getItens().forEach(item -> Hibernate.initialize(item.getListaServico()));
            return nota;
        }, EnumSet.of(SituacaoNotaFiscal.RASCUNHO, SituacaoNotaFiscal.ERRO), repository::save, nota -> {
            travaHomologacao.verificarViaAcbr(cadastroClient.buscarConfiguracaoFiscal(nota.getEmpresaId()), nota.getAmbiente());
            EmpresaFiscalDTO prestador = cadastroClient.buscarEmpresa(nota.getEmpresaId());
            ClienteFiscalDTO tomador = cadastroClient.buscarCliente(nota.getClienteId());
            String comandoAdicionar = iniBuilder.construirComandoAdicionarRps(nota, prestador, tomador, NUMERO_LOTE);
            return () -> transmitir(comandoAdicionar);
        });
        return mapper.toResponse(emitida);
    }

    private Consumer<NotaFiscalServico> transmitir(String comandoAdicionar) {
        try {
            String respostaAdicionar = acbrMonitorClient.enviarComando(acbrHost, acbrPorta, comandoAdicionar);
            if (acbrMonitorClient.respostaComErro(respostaAdicionar)) {
                return resultado(SituacaoNotaFiscal.REJEITADA, respostaAdicionar);
            }

            String comandoEnviar = iniBuilder.construirComandoEnviarLote(NUMERO_LOTE);
            String respostaEnviar = acbrMonitorClient.enviarComando(acbrHost, acbrPorta, comandoEnviar);
            return resultado(acbrMonitorClient.respostaComErro(respostaEnviar)
                    ? SituacaoNotaFiscal.REJEITADA : SituacaoNotaFiscal.AUTORIZADA, respostaEnviar);
        } catch (IOException ex) {
            return resultado(SituacaoNotaFiscal.ERRO, "Falha de comunicação com o ACBr Monitor: " + ex.getMessage());
        }
    }

    private Consumer<NotaFiscalServico> resultado(SituacaoNotaFiscal situacao, String mensagem) {
        return nota -> {
            nota.setSituacao(situacao);
            nota.setMensagemSefaz(truncar(mensagem, 500));
        };
    }

    private String truncar(String texto, int max) {
        if (texto == null) {
            return null;
        }
        return texto.length() <= max ? texto : texto.substring(0, max);
    }

    NotaFiscalServico buscarEntidade(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Nota fiscal de serviço", id));
    }
}
