package br.com.cactuserp.pdv.service.autorizacao;

import br.com.cactuserp.pdv.entity.Colaborador;
import br.com.cactuserp.pdv.entity.NivelAutorizacao;
import br.com.cactuserp.pdv.entity.PdvOperador;
import br.com.cactuserp.pdv.repository.PdvOperadorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyChar;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AutorizacaoGerencialServiceTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final CrachaHasher hasher = new CrachaHasher("segredo-teste");
    private PdvOperadorRepository repo;
    private AutorizacaoAuditoria auditoria;
    private MutableClock clock;
    private AutorizacaoGerencialService service;
    private PdvOperador gerente;
    private PdvOperador operador;

    @BeforeEach
    void preparar() {
        repo = mock(PdvOperadorRepository.class);
        auditoria = mock(AutorizacaoAuditoria.class);
        clock = new MutableClock();
        service = new AutorizacaoGerencialService(repo, encoder, hasher, auditoria, 3, 300, clock);
        gerente = operador(1L, "gerente", "1234", NivelAutorizacao.G);
        operador = operador(2L, "caixa1", "9999", NivelAutorizacao.O);
        gerente.setCrachaHash(hasher.hash("CRACHA-GER"));
        operador.setCrachaHash(hasher.hash("CRACHA-OP"));
        when(repo.findByLogin("gerente")).thenReturn(Optional.of(gerente));
        when(repo.findByLogin("caixa1")).thenReturn(Optional.of(operador));
        when(repo.findByCrachaHash(gerente.getCrachaHash())).thenReturn(Optional.of(gerente));
        when(repo.findByCrachaHash(operador.getCrachaHash())).thenReturn(Optional.of(operador));
        when(repo.findByCrachaHash(hasher.hash("DESCONHECIDO"))).thenReturn(Optional.empty());
    }

    @Test
    void crachaMaisSenhaDoGerenteAutorizaEAudita() {
        assertThat(service.autorizarPorCracha("  CRACHA-GER\r\n", "1234", "Cancelar item")).isSameAs(gerente);
        verify(auditoria).registrar(eq("Cancelar item"), eq(MetodoAutorizacao.CRACHA_SENHA), eq('A'), any(), eq(1L), eq("gerente"));
    }

    @Test
    void loginMaisSenhaContinuaFuncionando() {
        assertThat(service.autorizarPorLogin("gerente", "1234", "Sangria")).isSameAs(gerente);
        verify(auditoria).registrar(eq("Sangria"), eq(MetodoAutorizacao.LOGIN_SENHA), eq('A'), any(), eq(1L), eq("gerente"));
    }

    @Test
    void crachaDeOperadorComumERecusadoMesmoComSenhaCorreta() {
        assertThatThrownBy(() -> service.autorizarPorCracha("CRACHA-OP", "9999", "Desconto"))
                .hasMessageContaining("Necessário Gerente ou Supervisor");
        verify(auditoria).registrar(eq("Desconto"), eq(MetodoAutorizacao.CRACHA_SENHA), eq('N'), anyString(), eq(2L), eq("caixa1"));
    }

    @Test
    void senhaErradaOuCrachaDesconhecidoDaMesmaMensagemGenerica() {
        assertThatThrownBy(() -> service.autorizarPorCracha("CRACHA-GER", "errada", "x")).hasMessage("Cartão ou senha inválidos.");
        assertThatThrownBy(() -> service.autorizarPorCracha("DESCONHECIDO", "1234", "x")).hasMessage("Cartão ou senha inválidos.");
    }

    @Test
    void auditoriaNuncaRecebeOCodigoDoCracha() {
        service.autorizarPorCracha("CRACHA-GER", "1234", "acao");
        verify(auditoria, never()).registrar(any(), any(), anyChar(), any(), any(), eq("CRACHA-GER"));
    }

    @Test
    void bloqueiaAposMaxTentativasLiberaDepoisDoTempoEZeraNoAcerto() {
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> service.autorizarPorCracha("CRACHA-GER", "errada", "x")).hasMessage("Cartão ou senha inválidos.");
        }
        // 4ª tentativa, mesmo com a senha certa, é barrada
        assertThatThrownBy(() -> service.autorizarPorCracha("CRACHA-GER", "1234", "x"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Muitas tentativas");
        verify(auditoria).registrar(eq("x"), eq(MetodoAutorizacao.CRACHA_SENHA), eq('B'), anyString(), eq(1L), eq("gerente"));
        clock.avancar(Duration.ofSeconds(301));
        assertThat(service.autorizarPorCracha("CRACHA-GER", "1234", "x")).isSameAs(gerente);
        // contador zerado: duas falhas não bloqueiam
        assertThatThrownBy(() -> service.autorizarPorCracha("CRACHA-GER", "errada", "x")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.autorizarPorCracha("CRACHA-GER", "errada", "x")).isInstanceOf(IllegalArgumentException.class);
        assertThat(service.autorizarPorCracha("CRACHA-GER", "1234", "x")).isSameAs(gerente);
    }

    @Test
    void vincularExigeSenhaDoTitularNivelEUnicidade() {
        PdvOperador outro = operador(3L, "sup", "5555", NivelAutorizacao.S);
        when(repo.findById(3L)).thenReturn(Optional.of(outro));
        when(repo.findById(2L)).thenReturn(Optional.of(operador));
        when(repo.findByCrachaHash(hasher.hash("NOVO-CODIGO"))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.vincularCracha(3L, "NOVO-CODIGO", "errada")).hasMessage("Senha do titular inválida.");
        assertThatThrownBy(() -> service.vincularCracha(2L, "NOVO-CODIGO", "9999")).hasMessageContaining("Só Gerente ou Supervisor");
        assertThatThrownBy(() -> service.vincularCracha(3L, "CRACHA-GER", "5555")).hasMessageContaining("já está vinculado");
        assertThatThrownBy(() -> service.vincularCracha(3L, "abc", "5555")).hasMessageContaining("entre 4 e 64");

        service.vincularCracha(3L, "NOVO-CODIGO", "5555");
        assertThat(outro.getCrachaHash()).isEqualTo(hasher.hash("NOVO-CODIGO")).doesNotContain("NOVO-CODIGO");
        verify(repo).save(outro);
    }

    @Test
    void hashEDeterministicoNormalizadoENuncaOCodigo() {
        assertThat(hasher.hash("ABC123")).isEqualTo(hasher.hash(" ABC123\n")).hasSize(64).isNotEqualTo("ABC123");
        assertThat(new CrachaHasher("outro").hash("ABC123")).isNotEqualTo(hasher.hash("ABC123"));
    }

    private PdvOperador operador(long id, String login, String senha, NivelAutorizacao nivel) {
        PdvOperador o = new PdvOperador();
        o.setId(id);
        o.setLogin(login);
        o.setSenha(encoder.encode(senha));
        Colaborador c = new Colaborador();
        c.setNivelAutorizacao(nivel);
        o.setColaborador(c);
        return o;
    }

    private static final class MutableClock extends Clock {
        private Instant agora = Instant.parse("2026-12-23T10:00:00Z");

        void avancar(Duration d) {
            agora = agora.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return agora;
        }
    }
}
