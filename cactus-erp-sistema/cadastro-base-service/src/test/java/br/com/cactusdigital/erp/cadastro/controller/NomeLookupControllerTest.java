package br.com.cactusdigital.erp.cadastro.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.cactusdigital.erp.cadastro.dto.NomeItem;
import br.com.cactusdigital.erp.cadastro.repository.ClienteRepository;
import br.com.cactusdigital.erp.cadastro.repository.ColaboradorRepository;
import br.com.cactusdigital.erp.cadastro.repository.EmpresaRepository;
import br.com.cactusdigital.erp.cadastro.repository.FornecedorRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class NomeLookupControllerTest {

    private final ProdutoRepository produtos = mock(ProdutoRepository.class);
    private final ClienteRepository clientes = mock(ClienteRepository.class);
    private final ColaboradorRepository colaboradores = mock(ColaboradorRepository.class);
    private final FornecedorRepository fornecedores = mock(FornecedorRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final NomeLookupController controller =
            new NomeLookupController(produtos, clientes, colaboradores, fornecedores, empresas);

    @Test
    void resolveNomesEIgnoraIdsInexistentes() {
        when(produtos.buscarNomes(anyList())).thenReturn(List.of(new NomeItem(1L, "Arroz"), new NomeItem(2L, "Feijão")));

        Map<Long, String> nomes = controller.produtos(List.of(1L, 2L, 99L));

        assertThat(nomes).containsOnlyKeys(1L, 2L).containsEntry(1L, "Arroz").containsEntry(2L, "Feijão");
    }

    @Test
    void listaVaziaNaoConsultaOBanco() {
        assertThat(controller.clientes(List.of())).isEmpty();
        verifyNoInteractions(clientes);
    }

    @Test
    void aceitaExatamenteOLimiteERecusaAcima() {
        when(empresas.buscarNomes(anyList())).thenReturn(List.of());
        List<Long> noLimite = LongStream.rangeClosed(1, 500).boxed().toList();
        List<Long> acima = LongStream.rangeClosed(1, 501).boxed().toList();

        assertThat(controller.empresas(noLimite)).isEmpty();
        assertThatThrownBy(() -> controller.empresas(acima)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.fornecedores(acima)).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> controller.colaboradores(acima)).isInstanceOf(BusinessException.class);
    }

    @Test
    void cadaEndpointExigeAAuthorityDeConsultaDoSeuCadastro() throws Exception {
        assertThat(authority("produtos")).isEqualTo("hasAuthority('CADASTRO_PRODUTO_CONSULTAR')");
        assertThat(authority("clientes")).isEqualTo("hasAuthority('CADASTRO_CLIENTE_CONSULTAR')");
        assertThat(authority("colaboradores")).isEqualTo("hasAuthority('CADASTRO_COLABORADOR_CONSULTAR')");
        assertThat(authority("fornecedores")).isEqualTo("hasAuthority('CADASTRO_FORNECEDOR_CONSULTAR')");
        assertThat(authority("empresas")).isEqualTo("hasAuthority('CADASTRO_EMPRESA_CONSULTAR')");
    }

    private static String authority(String metodo) throws Exception {
        return NomeLookupController.class.getMethod(metodo, List.class).getAnnotation(PreAuthorize.class).value();
    }
}
