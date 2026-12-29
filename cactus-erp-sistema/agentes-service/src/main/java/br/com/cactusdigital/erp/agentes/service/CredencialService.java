package br.com.cactusdigital.erp.agentes.service;

import br.com.cactusdigital.erp.agentes.byok.CifradorChave;
import br.com.cactusdigital.erp.agentes.byok.DadosCredencial;
import br.com.cactusdigital.erp.agentes.byok.FabricaModeloByok;
import br.com.cactusdigital.erp.agentes.byok.ValidadorUrlProvedor;
import br.com.cactusdigital.erp.agentes.config.ByokProperties;
import br.com.cactusdigital.erp.agentes.dto.CredenciaisResponse;
import br.com.cactusdigital.erp.agentes.dto.CredencialRequest;
import br.com.cactusdigital.erp.agentes.dto.CredencialResponse;
import br.com.cactusdigital.erp.agentes.dto.TesteConexaoResponse;
import br.com.cactusdigital.erp.agentes.entity.AgenteCredencial;
import br.com.cactusdigital.erp.agentes.entity.ProvedorIa;
import br.com.cactusdigital.erp.agentes.exception.AgentesErrorCode;
import br.com.cactusdigital.erp.agentes.llm.ModeloContabilizado;
import br.com.cactusdigital.erp.agentes.llm.ModeloLinguagem;
import br.com.cactusdigital.erp.agentes.repository.AgenteConsumoModeloRepository;
import br.com.cactusdigital.erp.agentes.repository.AgenteCredencialRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Chave de IA em nuvem trazida pela empresa (BYOK): cadastro, troca, remoção, teste e uso pelo roteador. A chave só
 * existe em claro em memória, durante a chamada; no banco fica cifrada, e nem log nem resposta a carregam.
 */
@Service
@RequiredArgsConstructor
public class CredencialService {

    private static final Logger log = LoggerFactory.getLogger(CredencialService.class);

    private final AgenteCredencialRepository credenciais;
    private final CifradorChave cifrador;
    private final ValidadorUrlProvedor validadorUrl;
    private final FabricaModeloByok fabrica;
    private final ByokProperties propriedades;
    private final AgenteConsumoModeloRepository consumos;

    public CredenciaisResponse listar(Long empresaId) {
        List<CredencialResponse> itens = credenciais.findByEmpresaId(empresaId).map(CredencialResponse::de).stream().toList();
        return new CredenciaisResponse(propriedades.habilitado(), itens);
    }

    @Transactional
    public CredencialResponse criar(Long empresaId, CredencialRequest pedido) {
        exigirHabilitado();
        if (credenciais.findByEmpresaId(empresaId).isPresent()) {
            throw new BusinessException(AgentesErrorCode.CREDENCIAL_JA_EXISTE);
        }
        if (pedido.chave() == null || pedido.chave().isBlank()) {
            throw new BusinessException(AgentesErrorCode.CHAVE_OBRIGATORIA);
        }
        String url = urlValida(pedido);
        AgenteCredencial c = AgenteCredencial.builder().empresaId(empresaId).provedor(pedido.provedor()).urlBase(url)
                .modelo(pedido.modelo().trim()).ativa(!Boolean.FALSE.equals(pedido.ativa())).build();
        aplicarChave(c, pedido.chave());
        log.info("Credencial de IA própria cadastrada (empresa {}, provedor {})", empresaId, c.getProvedor());
        return CredencialResponse.de(credenciais.save(c));
    }

    @Transactional
    public CredencialResponse atualizar(Long empresaId, Long id, CredencialRequest pedido) {
        exigirHabilitado();
        AgenteCredencial c = buscar(empresaId, id);
        String url = urlValida(pedido);
        c.setProvedor(pedido.provedor());
        c.setUrlBase(url);
        c.setModelo(pedido.modelo().trim());
        if (pedido.ativa() != null) {
            c.setAtiva(pedido.ativa());
        }
        if (pedido.chave() != null && !pedido.chave().isBlank()) {
            aplicarChave(c, pedido.chave());
            c.setUltimoTesteEm(null);
            c.setUltimoTesteOk(null);
        }
        log.info("Credencial de IA própria alterada (empresa {})", empresaId);
        return CredencialResponse.de(credenciais.save(c));
    }

    @Transactional
    public void remover(Long empresaId, Long id) {
        credenciais.delete(buscar(empresaId, id));
        log.info("Credencial de IA própria removida (empresa {})", empresaId);
    }

    /** Chamada mínima ao provedor (16 tokens). Sem transação aberta durante a rede; só o resultado é gravado. */
    public TesteConexaoResponse testar(Long empresaId, Long id) {
        exigirHabilitado();
        AgenteCredencial c = buscar(empresaId, id);
        boolean ok;
        String mensagem;
        try {
            ModeloLinguagem modelo = fabrica.criar(abrir(c), 16);
            modelo.responder("Responda apenas com a palavra: ok", "ping");
            ok = true;
            mensagem = "Conexão com o provedor confirmada";
        } catch (BusinessException e) {
            ok = false;
            mensagem = e.getMessage();
        } catch (RuntimeException e) {
            log.info("Teste da credencial de IA falhou (empresa {}): {}", empresaId, e.getClass().getSimpleName());
            ok = false;
            mensagem = "Não foi possível conectar: confira a chave, o modelo e a URL";
        }
        c.setUltimoTesteEm(Instant.now());
        c.setUltimoTesteOk(ok);
        credenciais.save(c);
        return new TesteConexaoResponse(ok, mensagem);
    }

    public boolean temCredencialAtiva(Long empresaId) {
        return propriedades.habilitado() && credenciais.findByEmpresaIdAndAtivaTrue(empresaId).isPresent();
    }

    /** Modelo da credencial ativa da empresa (com contagem de consumo), ou vazio para o roteador usar o padrão. */
    public Optional<ModeloLinguagem> modeloDaEmpresa(Long empresaId) {
        if (!propriedades.habilitado()) {
            return Optional.empty();
        }
        return credenciais.findByEmpresaIdAndAtivaTrue(empresaId).map(c -> {
            ModeloLinguagem modelo = fabrica.criar(abrir(c));
            String mes = YearMonth.now(ZoneOffset.UTC).toString();
            return new ModeloContabilizado(modelo, (entrada, saida) -> {
                credenciais.somarConsumo(c.getId(), mes, entrada, saida);
                consumos.somar(empresaId, mes, c.getModelo(), entrada, saida);
            });
        });
    }

    private DadosCredencial abrir(AgenteCredencial c) {
        try {
            return new DadosCredencial(c.getProvedor(), c.getUrlBase(), c.getModelo(), cifrador.decifrar(c.getEmpresaId(), c.getChaveCifrada()));
        } catch (IllegalStateException e) {
            log.error("Credencial de IA da empresa {} não abre: {}", c.getEmpresaId(), e.getMessage());
            throw new BusinessException(AgentesErrorCode.MODELO_INDISPONIVEL, "A chave própria de IA não pôde ser aberta: cadastre-a novamente");
        }
    }

    private void aplicarChave(AgenteCredencial c, String chave) {
        String limpa = chave.trim();
        c.setChaveCifrada(cifrador.cifrar(c.getEmpresaId(), limpa));
        c.setChaveUltimos4(limpa.substring(limpa.length() - 4));
    }

    private String urlValida(CredencialRequest pedido) {
        if (pedido.provedor() != ProvedorIa.OPENAI_COMPATIVEL) {
            return null;
        }
        validadorUrl.validar(pedido.urlBase());
        return pedido.urlBase().trim().replaceAll("/+$", "");
    }

    private AgenteCredencial buscar(Long empresaId, Long id) {
        return credenciais.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new BusinessException(AgentesErrorCode.CREDENCIAL_NAO_ENCONTRADA));
    }

    private void exigirHabilitado() {
        if (!propriedades.habilitado()) {
            throw new BusinessException(AgentesErrorCode.BYOK_DESABILITADO);
        }
    }
}
