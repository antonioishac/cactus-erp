package br.com.cactusdigital.erp.seguranca.config;

import br.com.cactusdigital.erp.seguranca.entity.Usuario;
import br.com.cactusdigital.erp.seguranca.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * O usuário {@code admin} nasce (migration) com uma senha que está no repositório. Numa instalação de verdade ela é
 * trocada no primeiro boot por {@code CACTUS_ADMIN_SENHA_INICIAL}; sem isso o perfil {@code prod} não sobe.
 */
@Component
class AdministradorInicial implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdministradorInicial.class);
    static final String SENHA_DO_SEED = "TrocarNoPrimeiroAcesso@2026";

    private final UsuarioRepository usuarios;
    private final PasswordEncoder passwordEncoder;
    private final String senhaInicial;
    private final boolean producao;

    AdministradorInicial(UsuarioRepository usuarios, PasswordEncoder passwordEncoder,
            @Value("${CACTUS_ADMIN_SENHA_INICIAL:}") String senhaInicial, Environment ambiente) {
        this.usuarios = usuarios;
        this.passwordEncoder = passwordEncoder;
        this.senhaInicial = senhaInicial;
        this.producao = ambiente.acceptsProfiles(Profiles.of("prod"));
    }

    @Override
    public void run(ApplicationArguments args) {
        Usuario admin = usuarios.findByLogin("admin").orElse(null);
        if (admin == null || !admin.isAtivo() || !passwordEncoder.matches(SENHA_DO_SEED, admin.getSenhaHash())) {
            return; // já trocada (ou usuário desativado): a variável não sobrescreve a senha de ninguém
        }
        if (senhaInicial.length() >= 12 && !senhaInicial.equals(SENHA_DO_SEED)) {
            admin.setSenhaHash(passwordEncoder.encode(senhaInicial));
            // a senha mora num arquivo de instalação (.env): em produção o administrador a troca no primeiro acesso
            admin.setSenhaProvisoria(producao);
            usuarios.save(admin);
            log.info("Senha inicial do usuário admin definida por CACTUS_ADMIN_SENHA_INICIAL.");
        } else if (producao) {
            throw new IllegalStateException(
                    "Perfil prod: defina CACTUS_ADMIN_SENHA_INICIAL (12 caracteres ou mais) para o usuário admin.");
        }
    }
}
