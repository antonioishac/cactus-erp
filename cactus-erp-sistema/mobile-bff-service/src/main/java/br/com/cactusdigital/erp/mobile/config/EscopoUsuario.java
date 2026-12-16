package br.com.cactusdigital.erp.mobile.config;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.mobile.exception.MobileErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Empresa ativa e usuário vêm sempre do token, nunca do corpo da requisição: ninguém grava alerta em outra empresa. */
@Component
public class EscopoUsuario {

    public Long empresaId() {
        return claim("empresaId", MobileErrorCode.TOKEN_SEM_EMPRESA);
    }

    public Long usuarioId() {
        return claim("usuarioId", MobileErrorCode.TOKEN_SEM_USUARIO);
    }

    private Long claim(String nome, MobileErrorCode erro) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt && jwt.getClaim(nome) instanceof Number n) {
            return n.longValue();
        }
        throw new BusinessException(erro);
    }
}
