package br.com.cactusdigital.erp.loja.config;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.PapelUsuarioLoja;
import br.com.cactusdigital.erp.loja.entity.UsuarioLoja;
import br.com.cactusdigital.erp.loja.repository.UsuarioLojaRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Aplica o papel da equipe (loja_usuario) no painel do lojista. Só atua com token de lojista (claim lojaId) e
 * usuário cadastrado na equipe (claim login, ou sub, = e-mail). Loja com ao menos um membro nega quem não está na
 * equipe; loja sem equipe mantém o comportamento anterior (só authorities). Cadastro inativo é negado.
 */
@Component
@RequiredArgsConstructor
public class PapelLojaInterceptor implements HandlerInterceptor {

    private final UsuarioLojaRepository repository;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt) || !(jwt.getClaim("lojaId") instanceof Number loja)) {
            return true;
        }
        Set<PapelUsuarioLoja> permitidos = PoliticaPapelLoja.permitidos(request.getMethod(), request.getRequestURI());
        if (permitidos == null) {
            return true;
        }
        Optional<UsuarioLoja> membro = identificar(jwt).flatMap(email -> repository.findByLojaIdAndEmail(loja.longValue(), email));
        if (membro.isEmpty()) {
            // Loja com equipe cadastrada: quem não está nela não opera (fail-closed). Loja sem equipe segue como antes.
            if (repository.existsByLojaId(loja.longValue())) {
                throw new AccessDeniedException("Usuário fora da equipe da loja");
            }
            return true;
        }
        if (membro.get().getSituacao() != Situacao.ATIVO || !permitidos.contains(membro.get().getPapel())) {
            throw new AccessDeniedException("Papel da equipe sem permissão para esta operação");
        }
        return true;
    }

    private static Optional<String> identificar(Jwt jwt) {
        String id = jwt.getClaimAsString("login");
        if (id == null || id.isBlank()) {
            id = jwt.getSubject();
        }
        return id == null || id.isBlank() ? Optional.empty() : Optional.of(id.trim().toLowerCase(Locale.ROOT));
    }
}
