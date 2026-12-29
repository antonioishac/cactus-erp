package br.com.cactusdigital.erp.agentes.byok;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.agentes.config.ByokProperties;
import br.com.cactusdigital.erp.agentes.entity.AgenteCredencial;
import br.com.cactusdigital.erp.agentes.repository.AgenteCredencialRepository;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class RotacaoChaveMestraTest {

    private static final String VELHA = Base64.getEncoder().encodeToString("01234567890123456789012345678901".getBytes());
    private static final String NOVA = Base64.getEncoder().encodeToString("abcdefghijklmnopqrstuvwxyz012345".getBytes());

    private static CifradorChave cifrador(String atual, String anterior) {
        return new CifradorChave(new ByokProperties(true, atual, anterior, ""), true);
    }

    private static AgenteCredencial credencial(long empresa, String cifrado) {
        return AgenteCredencial.builder().empresaId(empresa).chaveCifrada(cifrado).build();
    }

    @Test
    void recifraOQueEstaNaChaveAnteriorEContaOQueNaoAbre() {
        AgenteCredencial antiga = credencial(1, cifrador(VELHA, "").cifrar(1L, "sk-um"));
        AgenteCredencial estragada = credencial(2, "v1:AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
        AgenteCredencialRepository repo = mock(AgenteCredencialRepository.class);
        when(repo.findAll()).thenReturn(List.of(antiga, estragada));
        RotacaoChaveMestra rotacao = new RotacaoChaveMestra(cifrador(NOVA, VELHA), repo);

        assertThat(rotacao.recifrarTodas()).isEqualTo(1);
        assertThat(cifrador(NOVA, "").decifrar(1L, antiga.getChaveCifrada())).isEqualTo("sk-um");
        assertThat(rotacao.recifrarTodas()).isEqualTo(1);
        verify(repo, times(1)).save(antiga);
    }
}
