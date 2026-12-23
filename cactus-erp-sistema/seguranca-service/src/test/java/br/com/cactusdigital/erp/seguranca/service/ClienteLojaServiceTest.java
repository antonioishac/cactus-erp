package br.com.cactusdigital.erp.seguranca.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;

class ClienteLojaServiceTest {

    private final RegisteredClientRepository repo = mock(RegisteredClientRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final ClienteLojaService service = new ClienteLojaService(repo, mock(JdbcTemplate.class), encoder);

    @Test
    void rotacionaGravandoSoHashEDevolvendoSecretNovo() {
        RegisteredClient atual = RegisteredClient.withId("id-1").clientId("loja-1")
                .clientSecret(encoder.encode("antigo"))
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .scope("internal")
                .clientSettings(ClientSettings.builder().setting("lojaId", "1").setting("descricao", "Matriz").build())
                .build();
        when(repo.findByClientId("loja-1")).thenReturn(atual);

        var resp = service.rotacionarSecret(1L);

        ArgumentCaptor<RegisteredClient> salvo = ArgumentCaptor.forClass(RegisteredClient.class);
        verify(repo).save(salvo.capture());
        assertThat(resp.clientSecret()).isNotBlank().isNotEqualTo("antigo");
        assertThat(salvo.getValue().getId()).isEqualTo("id-1");
        assertThat(salvo.getValue().getClientSecret()).isNotEqualTo(resp.clientSecret());
        assertThat(encoder.matches(resp.clientSecret(), salvo.getValue().getClientSecret())).isTrue();
        assertThat(encoder.matches("antigo", salvo.getValue().getClientSecret())).isFalse();
    }

    @Test
    void lancaNotFoundQuandoNaoExiste() {
        when(repo.findByClientId(any())).thenReturn(null);
        assertThatThrownBy(() -> service.rotacionarSecret(99L)).isInstanceOf(NotFoundException.class);
    }
}
