package br.com.cactusdigital.erp.agentes.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import br.com.cactusdigital.erp.agentes.byok.CifradorChave;
import br.com.cactusdigital.erp.agentes.byok.FabricaModeloByok;
import br.com.cactusdigital.erp.agentes.byok.ValidadorUrlProvedor;
import br.com.cactusdigital.erp.agentes.config.ByokProperties;
import br.com.cactusdigital.erp.agentes.dto.CredencialRequest;
import br.com.cactusdigital.erp.agentes.entity.ProvedorIa;
import br.com.cactusdigital.erp.agentes.repository.AgenteCredencialRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

class CredencialServiceTest {

    private final AgenteCredencialRepository repo = mock(AgenteCredencialRepository.class);
    private final FabricaModeloByok fabrica = mock(FabricaModeloByok.class);

    private CredencialService servico(boolean habilitado) {
        ByokProperties props = new ByokProperties(habilitado, "", "", "");
        return new CredencialService(repo, new CifradorChave(props, false), new ValidadorUrlProvedor("", false, n -> new java.net.InetAddress[0]),
                fabrica, props,
                mock(br.com.cactusdigital.erp.agentes.repository.AgenteConsumoModeloRepository.class));
    }

    @Test
    void desabilitadoNaoAceitaChaveNemTesteNemUsaCredencial() {
        CredencialService s = servico(false);
        var pedido = new CredencialRequest(ProvedorIa.ANTHROPIC, null, "claude-sonnet-5-5", "sk-12345678", true);
        assertThatThrownBy(() -> s.criar(1L, pedido)).isInstanceOf(BusinessException.class).hasMessageContaining("BYOK");
        assertThatThrownBy(() -> s.testar(1L, 1L)).isInstanceOf(BusinessException.class);
        assertThat(s.modeloDaEmpresa(1L)).isEmpty();
        assertThat(s.temCredencialAtiva(1L)).isFalse();
        assertThat(s.listar(1L).byokHabilitado()).isFalse();
        verifyNoInteractions(fabrica);
    }

    @Test
    void requestENaoImprimemAChave() {
        var pedido = new CredencialRequest(ProvedorIa.ANTHROPIC, null, "m", "sk-segredo-9999", true);
        assertThat(pedido.toString()).doesNotContain("segredo");
    }
}
