package br.com.cactuserp.pdv.service.autorizacao;

import br.com.cactuserp.pdv.entity.NivelAutorizacao;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

/**
 * Ponto único da autorização gerencial do PDV: o gerente/supervisor se identifica por <b>usuário + senha</b> ou por
 * <b>cartão de identificação (crachá) + senha</b>. Valida o nível (só G/S autoriza), limita tentativas com bloqueio
 * temporário (por login/crachá e por terminal) e grava toda tentativa em {@code PDV_AUTORIZACAO_GERENCIAL}.
 * A senha é sempre validada localmente (BCrypt), então funciona offline, como o login do PDV.
 */
@Service
public class AutorizacaoGerencialService {

    static final String MSG_CREDENCIAL_INVALIDA_LOGIN = "Login ou senha inválidos.";
    static final String MSG_CREDENCIAL_INVALIDA_CRACHA = "Cartão ou senha inválidos.";
    static final String MSG_SEM_PERMISSAO = "Usuário não tem permissão. Necessário Gerente ou Supervisor.";
    private static final String CHAVE_TERMINAL = "TERMINAL";

    private final PdvOperadorRepository operadorRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final CrachaHasher crachaHasher;
    private final AutorizacaoAuditoria auditoria;
    private final ControleTentativas porCredencial;
    private final ControleTentativas porTerminal;

    @Autowired
    public AutorizacaoGerencialService(PdvOperadorRepository operadorRepository, BCryptPasswordEncoder passwordEncoder,
                                       CrachaHasher crachaHasher, AutorizacaoAuditoria auditoria,
                                       @Value("${cactus.pdv.autorizacao.max-tentativas:5}") int maxTentativas,
                                       @Value("${cactus.pdv.autorizacao.bloqueio-segundos:300}") int bloqueioSegundos) {
        this(operadorRepository, passwordEncoder, crachaHasher, auditoria, maxTentativas, bloqueioSegundos, Clock.systemDefaultZone());
    }

    AutorizacaoGerencialService(PdvOperadorRepository operadorRepository, BCryptPasswordEncoder passwordEncoder,
                                CrachaHasher crachaHasher, AutorizacaoAuditoria auditoria, int maxTentativas,
                                int bloqueioSegundos, Clock clock) {
        this.operadorRepository = operadorRepository;
        this.passwordEncoder = passwordEncoder;
        this.crachaHasher = crachaHasher;
        this.auditoria = auditoria;
        Duration bloqueio = Duration.ofSeconds(bloqueioSegundos);
        this.porCredencial = new ControleTentativas(maxTentativas, bloqueio, clock);
        // O terminal inteiro tem folga maior (varredura de logins/crachás diferentes), mas também trava.
        this.porTerminal = new ControleTentativas(maxTentativas * 3, bloqueio, clock);
    }

    /* Sem @Transactional: a auditoria grava via JDBC e precisa de commit próprio (numa tx readOnly o INSERT falha). */
    public PdvOperador autorizarPorLogin(String login, String senha, String acao) {
        if (vazio(login) || vazio(senha)) {
            throw new IllegalArgumentException("Informe login e senha.");
        }
        String l = login.trim();
        PdvOperador op = operadorRepository.findByLogin(l).orElse(null);
        return autorizar(MetodoAutorizacao.LOGIN_SENHA, "L:" + l.toLowerCase(), op, l, senha, acao, MSG_CREDENCIAL_INVALIDA_LOGIN);
    }

    /* Sem @Transactional: a auditoria grava via JDBC e precisa de commit próprio (numa tx readOnly o INSERT falha). */
    public PdvOperador autorizarPorCracha(String codigoCracha, String senha, String acao) {
        if (vazio(codigoCracha) || vazio(senha)) {
            throw new IllegalArgumentException("Passe o cartão e informe a senha.");
        }
        String hash = crachaHasher.hash(codigoCracha);
        PdvOperador op = operadorRepository.findByCrachaHash(hash).orElse(null);
        // Auditoria de crachá desconhecido: só um rótulo, nunca o código nem o hash.
        return autorizar(MetodoAutorizacao.CRACHA_SENHA, "C:" + hash, op, op == null ? "(cartão desconhecido)" : op.getLogin(),
                senha, acao, MSG_CREDENCIAL_INVALIDA_CRACHA);
    }

    private PdvOperador autorizar(MetodoAutorizacao metodo, String chave, PdvOperador op, String loginAuditoria,
                                  String senha, String acao, String msgInvalida) {
        long espera = Math.max(porCredencial.segundosBloqueado(chave), porTerminal.segundosBloqueado(CHAVE_TERMINAL));
        if (espera > 0) {
            auditoria.registrar(acao, metodo, 'B', "bloqueado por excesso de tentativas", op == null ? null : op.getId(), loginAuditoria);
            throw new IllegalStateException("Muitas tentativas inválidas. Aguarde " + formatar(espera) + " para tentar novamente.");
        }
        // Compara sempre com um hash (mesmo sem operador) para não vazar por tempo se o login/cartão existe.
        String hashSenha = op == null || op.getSenha() == null ? "$2a$10$invalidinvalidinvalidinvalidinvalidinvalidinvalidinvalidin" : op.getSenha();
        boolean senhaOk;
        try {
            senhaOk = passwordEncoder.matches(senha, hashSenha);
        } catch (IllegalArgumentException e) {
            senhaOk = false;
        }
        if (op == null || !senhaOk) {
            falhar(chave);
            auditoria.registrar(acao, metodo, 'N', "credencial inválida", op == null ? null : op.getId(), loginAuditoria);
            throw new IllegalArgumentException(msgInvalida);
        }
        NivelAutorizacao nivel = op.getColaborador() == null ? null : op.getColaborador().getNivelAutorizacao();
        if (nivel == null || !nivel.podeAutorizarMovimento()) {
            falhar(chave);
            auditoria.registrar(acao, metodo, 'N', "sem permissão (nível " + nivel + ")", op.getId(), op.getLogin());
            throw new IllegalArgumentException(MSG_SEM_PERMISSAO);
        }
        porCredencial.registrarSucesso(chave);
        porTerminal.registrarSucesso(CHAVE_TERMINAL);
        auditoria.registrar(acao, metodo, 'A', null, op.getId(), op.getLogin());
        return op;
    }

    private void falhar(String chave) {
        porCredencial.registrarFalha(chave);
        porTerminal.registrarFalha(CHAVE_TERMINAL);
    }

    // ------------------------------------------------------------------ cadastro do crachá

    /** Gerentes/supervisores que podem ter crachá vinculado. */
    @Transactional(readOnly = true)
    public List<PdvOperador> listarAutorizadores() {
        return operadorRepository.findByNiveis(List.of(NivelAutorizacao.G, NivelAutorizacao.S));
    }

    /**
     * Vincula o crachá ao operador. Exige a senha do próprio dono (ninguém planta crachá em nome de outro) e que o
     * código ainda não pertença a outra pessoa. Só G/S podem ter crachá de autorização.
     */
    @Transactional
    public void vincularCracha(Long operadorId, String codigoCracha, String senhaDoDono) {
        String codigo = CrachaHasher.normalizar(codigoCracha);
        if (codigo.length() < 4 || codigo.length() > 64) {
            throw new IllegalArgumentException("O código do cartão deve ter entre 4 e 64 caracteres.");
        }
        PdvOperador op = operadorRepository.findById(operadorId)
                .orElseThrow(() -> new IllegalArgumentException("Operador não encontrado."));
        NivelAutorizacao nivel = op.getColaborador().getNivelAutorizacao();
        if (nivel == null || !nivel.podeAutorizarMovimento()) {
            throw new IllegalArgumentException("Só Gerente ou Supervisor pode ter cartão de autorização.");
        }
        if (vazio(senhaDoDono) || !passwordEncoder.matches(senhaDoDono, op.getSenha())) {
            throw new IllegalArgumentException("Senha do titular inválida.");
        }
        String hash = crachaHasher.hash(codigo);
        operadorRepository.findByCrachaHash(hash).ifPresent(outro -> {
            if (!outro.getId().equals(op.getId())) {
                throw new IllegalArgumentException("Este cartão já está vinculado a outro usuário.");
            }
        });
        op.setCrachaHash(hash);
        operadorRepository.save(op);
    }

    @Transactional
    public void removerCracha(Long operadorId) {
        PdvOperador op = operadorRepository.findById(operadorId)
                .orElseThrow(() -> new IllegalArgumentException("Operador não encontrado."));
        op.setCrachaHash(null);
        operadorRepository.save(op);
    }

    private static String formatar(long segundos) {
        return segundos >= 60 ? ((segundos + 59) / 60) + " min" : segundos + " s";
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}
