package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.ConsultaDfeResponse;
import br.com.cactusdigital.erp.fiscal.dto.DfeControleResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.DfeControleNsu;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.repository.DfeControleNsuRepository;
import br.com.cactusdigital.erp.fiscal.sefaz.DfeProperties;
import br.com.cactusdigital.erp.fiscal.sefaz.DistribuicaoDfe;
import br.com.cactusdigital.erp.fiscal.sefaz.DocumentoDistribuido;
import br.com.cactusdigital.erp.fiscal.sefaz.FalhaComunicacaoSefazException;
import br.com.cactusdigital.erp.fiscal.sefaz.RetornoDistribuicaoDfe;
import br.com.cactusdigital.erp.fiscal.sefaz.TravaSomenteHomologacao;
import java.time.Clock;
import java.time.Instant;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Distribuição DF-e com controle de NSU. Regras que protegem a empresa de bloqueio por consumo indevido (cStat 656):
 * <ul>
 *   <li>uma consulta por vez por empresa+ambiente (lock na linha de controle);</li>
 *   <li>o último NSU só avança (nunca volta) e só depois de gravar os documentos do lote;</li>
 *   <li>137 (nenhum documento), 656 (consumo indevido), qualquer outra rejeição ou ultNSU = maxNSU bloqueiam novas
 *       consultas por, no mínimo, 1 hora ({@link DfeProperties#PISO_INTERVALO});</li>
 *   <li>falha de comunicação bloqueia por {@code esperaAposFalha}; nunca há repetição automática;</li>
 *   <li>cada execução consome no máximo {@code maxLotesPorConsulta} lotes seguidos.</li>
 * </ul>
 * Toda chamada passa por {@link TravaSomenteHomologacao} antes de qualquer acesso ao token ou à SEFAZ.
 */
@Service
@RequiredArgsConstructor
public class DistribuicaoDfeService {

    private static final Logger log = LoggerFactory.getLogger(DistribuicaoDfeService.class);

    private final CadastroClient cadastroClient;
    private final TravaSomenteHomologacao travaHomologacao;
    private final DistribuicaoDfe distribuicao;
    private final DfeControleNsuRepository controleRepository;
    private final ArmazenadorDfe armazenador;
    private final DfeProperties properties;
    private final Clock relogio;

    /** distNSU: consome os documentos novos a partir do último NSU guardado. */
    @Transactional(noRollbackFor = {BusinessException.class, FalhaComunicacaoSefazException.class})
    public ConsultaDfeResponse consultarNovos(Long empresaId) {
        Contexto ctx = abrir(empresaId);
        int lotes = 0;
        int recebidos = 0;
        int novos = 0;
        RetornoDistribuicaoDfe retorno;
        while (true) {
            retorno = chamar(ctx, () -> distribuicao.consultarPorUltimoNsu(ctx.ambiente, ctx.emitente, ctx.configuracao, ctx.controle.getUltimoNsu()));
            lotes++;
            recebidos += retorno.documentos().size();
            novos += registrarLote(ctx, retorno);
            if (!continuarLendo(retorno) || lotes >= properties.maxLotesPorConsulta()) {
                break;
            }
        }
        aplicarEspera(ctx, retorno);
        controleRepository.save(ctx.controle);
        return resposta(ctx.controle, retorno, lotes, recebidos, novos);
    }

    /** consNSU: um NSU específico (não mexe no último NSU guardado). */
    @Transactional(noRollbackFor = {BusinessException.class, FalhaComunicacaoSefazException.class})
    public ConsultaDfeResponse consultarNsu(Long empresaId, String nsu) {
        return consultarPontual(empresaId, c -> distribuicao.consultarPorNsu(c.ambiente, c.emitente, c.configuracao, nsu));
    }

    /** consChNFe: uma NF-e pela chave (não mexe no último NSU guardado). */
    @Transactional(noRollbackFor = {BusinessException.class, FalhaComunicacaoSefazException.class})
    public ConsultaDfeResponse consultarChave(Long empresaId, String chaveAcesso) {
        return consultarPontual(empresaId, c -> distribuicao.consultarPorChave(c.ambiente, c.emitente, c.configuracao, chaveAcesso));
    }

    @Transactional(readOnly = true)
    public DfeControleResponse buscarControle(Long empresaId) {
        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(empresaId);
        AmbienteFiscal ambiente = ambienteDe(configuracao);
        return controleRepository.findByEmpresaIdAndAmbiente(empresaId, ambiente)
                .map(DfeControleResponse::de)
                .orElseGet(() -> DfeControleResponse.de(DfeControleNsu.builder().empresaId(empresaId).ambiente(ambiente).build()));
    }

    @Transactional
    public DfeControleResponse definirAgendamento(Long empresaId, boolean ativo) {
        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(empresaId);
        AmbienteFiscal ambiente = ambienteDe(configuracao);
        travaHomologacao.verificar(configuracao, ambiente);
        controleRepository.garantir(empresaId, ambiente.name());
        DfeControleNsu controle = controleRepository.buscarParaAtualizar(empresaId, ambiente).orElseThrow();
        controle.setAgendamentoAtivo(ativo);
        return DfeControleResponse.de(controleRepository.save(controle));
    }

    private ConsultaDfeResponse consultarPontual(Long empresaId, Function<Contexto, RetornoDistribuicaoDfe> consulta) {
        Contexto ctx = abrir(empresaId);
        RetornoDistribuicaoDfe retorno = chamar(ctx, () -> consulta.apply(ctx));
        int novos = 0;
        for (DocumentoDistribuido documento : retorno.documentos()) {
            if (armazenador.armazenar(ctx.empresaId, ctx.ambiente, documento)) {
                novos++;
            }
        }
        // Só bloqueia quando a SEFAZ reclamou de consumo: a consulta pontual não indica "sem novidades" como a distNSU.
        ctx.controle.setUltimaConsulta(ctx.agora);
        ctx.controle.setUltimoCodigoStatus(retorno.codigoStatus());
        ctx.controle.setUltimoMotivo(truncar(retorno.motivo()));
        if (RetornoDistribuicaoDfe.CONSUMO_INDEVIDO.equals(retorno.codigoStatus())) {
            ctx.controle.setProximaConsultaApos(ctx.agora.plus(properties.intervaloMinimoConsulta()));
        }
        controleRepository.save(ctx.controle);
        return resposta(ctx.controle, retorno, 1, retorno.documentos().size(), novos);
    }

    /** Valida a trava, resolve ambiente e trava a linha de controle; recusa se ainda está dentro do intervalo mínimo. */
    private Contexto abrir(Long empresaId) {
        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(empresaId);
        AmbienteFiscal ambiente = ambienteDe(configuracao);
        travaHomologacao.verificar(configuracao, ambiente);
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(empresaId);
        controleRepository.garantir(empresaId, ambiente.name());
        DfeControleNsu controle = controleRepository.buscarParaAtualizar(empresaId, ambiente).orElseThrow();
        Instant agora = relogio.instant();
        if (controle.bloqueadoEm(agora)) {
            throw new BusinessException(FiscalErrorCode.DFE_CONSULTA_AGUARDAR,
                    "Nova consulta de distribuição DF-e só a partir de " + controle.getProximaConsultaApos()
                            + " (último retorno: " + controle.getUltimoCodigoStatus() + ")");
        }
        return new Contexto(empresaId, ambiente, configuracao, emitente, controle, agora);
    }

    private RetornoDistribuicaoDfe chamar(Contexto ctx, java.util.function.Supplier<RetornoDistribuicaoDfe> chamada) {
        try {
            return chamada.get();
        } catch (FalhaComunicacaoSefazException ex) {
            ctx.controle.setProximaConsultaApos(ctx.agora.plus(properties.esperaAposFalha()));
            ctx.controle.setUltimaConsulta(ctx.agora);
            controleRepository.save(ctx.controle);
            throw new BusinessException(FiscalErrorCode.FALHA_COMUNICACAO_SEFAZ, ex.getMessage());
        }
    }

    /** Grava os documentos do lote e só então avança o NSU. */
    private int registrarLote(Contexto ctx, RetornoDistribuicaoDfe retorno) {
        int novos = 0;
        for (DocumentoDistribuido documento : retorno.documentos()) {
            if (armazenador.armazenar(ctx.empresaId, ctx.ambiente, documento)) {
                novos++;
            }
        }
        DfeControleNsu controle = ctx.controle;
        controle.setUltimaConsulta(ctx.agora);
        controle.setUltimoCodigoStatus(retorno.codigoStatus());
        controle.setUltimoMotivo(truncar(retorno.motivo()));
        if (retorno.maximoNsu() != null) {
            controle.setMaximoNsu(retorno.maximoNsu());
        }
        if (maior(retorno.ultimoNsu(), controle.getUltimoNsu())) {
            controle.setUltimoNsu(retorno.ultimoNsu());
        }
        return novos;
    }

    /** Só segue para outro lote quando a SEFAZ entregou documentos e ainda há NSU adiante. */
    private static boolean continuarLendo(RetornoDistribuicaoDfe retorno) {
        return RetornoDistribuicaoDfe.DOCUMENTOS_LOCALIZADOS.equals(retorno.codigoStatus())
                && retorno.ultimoNsu() != null && retorno.maximoNsu() != null
                && maior(retorno.maximoNsu(), retorno.ultimoNsu());
    }

    /** Depois do último lote: qualquer coisa diferente de "ainda há NSU a consumir" bloqueia pelo intervalo mínimo. */
    private void aplicarEspera(Contexto ctx, RetornoDistribuicaoDfe ultimo) {
        boolean aindaHaNsu = continuarLendo(ultimo);
        if (aindaHaNsu) {
            // Parou pelo limite de lotes: a próxima execução (manual ou agendada) retoma sem esperar a SEFAZ.
            ctx.controle.setProximaConsultaApos(null);
            return;
        }
        ctx.controle.setProximaConsultaApos(ctx.agora.plus(properties.intervaloMinimoConsulta()));
        if (!RetornoDistribuicaoDfe.DOCUMENTOS_LOCALIZADOS.equals(ultimo.codigoStatus())) {
            log.info("DF-e empresa {}: cStat {} - {}. Próxima consulta só após {}", ctx.empresaId, ultimo.codigoStatus(), ultimo.motivo(),
                    ctx.controle.getProximaConsultaApos());
        }
    }

    private static ConsultaDfeResponse resposta(DfeControleNsu controle, RetornoDistribuicaoDfe retorno, int lotes, int recebidos, int novos) {
        return new ConsultaDfeResponse(retorno.codigoStatus(), retorno.motivo(), lotes, recebidos, novos,
                controle.getUltimoNsu(), controle.getMaximoNsu(), controle.getProximaConsultaApos());
    }

    /** ambienteFiscal vazio ou desconhecido cai em HOMOLOGACAO: nunca presumir produção. */
    static AmbienteFiscal ambienteDe(EmpresaConfiguracaoFiscalDTO configuracao) {
        return configuracao != null && "PRODUCAO".equalsIgnoreCase(configuracao.ambienteFiscal())
                ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO;
    }

    /** Compara NSU numericamente (15 dígitos). Valor nulo/ilegível nunca é "maior". */
    static boolean maior(String a, String b) {
        try {
            return a != null && b != null && Long.parseLong(a) > Long.parseLong(b);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static String truncar(String motivo) {
        return motivo == null || motivo.length() <= 255 ? motivo : motivo.substring(0, 255);
    }

    private record Contexto(Long empresaId, AmbienteFiscal ambiente, EmpresaConfiguracaoFiscalDTO configuracao,
                            EmpresaFiscalDTO emitente, DfeControleNsu controle, Instant agora) {
    }
}
