package br.com.cactusdigital.erp.seguranca.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.seguranca.entity.Usuario;
import br.com.cactusdigital.erp.seguranca.repository.UsuarioRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;

/** Uma instalação em produção não pode subir com senha ou segredo que estão no repositório. */
class ImplantacaoSeguraTest {

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);

    private static MockEnvironment prod() {
        MockEnvironment ambiente = new MockEnvironment();
        ambiente.setActiveProfiles("prod");
        return ambiente;
    }

    private Usuario adminComSenha(String senha) {
        Usuario admin = new Usuario();
        admin.setLogin("admin");
        admin.setAtivo(true);
        admin.setSenhaHash(encoder.encode(senha));
        when(usuarios.findByLogin("admin")).thenReturn(Optional.of(admin));
        return admin;
    }

    @Test
    void producaoSemSenhaInicialNaoSobe() {
        adminComSenha(AdministradorInicial.SENHA_DO_SEED);

        assertThatThrownBy(() -> new AdministradorInicial(usuarios, encoder, "", prod()).run(null))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void senhaInicialSubstituiADoSeed() {
        Usuario admin = adminComSenha(AdministradorInicial.SENHA_DO_SEED);

        new AdministradorInicial(usuarios, encoder, "uma-senha-so-minha", prod()).run(null);

        assertThat(encoder.matches("uma-senha-so-minha", admin.getSenhaHash())).isTrue();
        assertThat(admin.isSenhaProvisoria()).isTrue();
        verify(usuarios).save(admin);
    }

    @Test
    void senhaJaTrocadaNaoEMexida() {
        adminComSenha("trocada-pelo-usuario");

        new AdministradorInicial(usuarios, encoder, "outra-senha-inicial", prod()).run(null);

        verify(usuarios, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void producaoRecusaOSegredoDeDesenvolvimentoEntreServicos() {
        RegisteredClientRepository clientes = mock(RegisteredClientRepository.class);

        assertThatThrownBy(() -> new OAuth2ClientSeeder(clientes, encoder, OAuth2ClientSeeder.SEGREDO_DEV_SERVICO, prod()))
                .isInstanceOf(IllegalStateException.class);
    }
}
