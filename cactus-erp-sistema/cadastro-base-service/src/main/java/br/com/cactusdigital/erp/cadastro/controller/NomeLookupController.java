package br.com.cactusdigital.erp.cadastro.controller;

import br.com.cactusdigital.erp.cadastro.dto.NomeItem;
import br.com.cactusdigital.erp.cadastro.repository.ClienteRepository;
import br.com.cactusdigital.erp.cadastro.repository.ColaboradorRepository;
import br.com.cactusdigital.erp.cadastro.repository.EmpresaRepository;
import br.com.cactusdigital.erp.cadastro.repository.FornecedorRepository;
import br.com.cactusdigital.erp.cadastro.repository.ProdutoRepository;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lookup id -> nome em lote, consumido pelos relatórios exportados (PDF/Excel) dos outros serviços
 * pra trocar "#id" por nome. Somente leitura, no máximo {@value #LIMITE_IDS} ids por chamada e a
 * mesma authority de consulta do cadastro correspondente. Ids inexistentes ficam fora do mapa.
 */
@Tag(name = "Lookup de nomes", description = "Resolução id -> nome em lote (uso interno dos relatórios)")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class NomeLookupController {

    static final int LIMITE_IDS = 500;

    private final ProdutoRepository produtoRepository;
    private final ClienteRepository clienteRepository;
    private final ColaboradorRepository colaboradorRepository;
    private final FornecedorRepository fornecedorRepository;
    private final EmpresaRepository empresaRepository;

    @Operation(summary = "Nomes de produtos em lote")
    @GetMapping("/produtos/nomes")
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_CONSULTAR')")
    public Map<Long, String> produtos(@RequestParam List<Long> ids) {
        return resolver(ids, produtoRepository::buscarNomes);
    }

    @Operation(summary = "Estoque mínimo dos produtos em lote", description = "Só entram produtos com mínimo definido")
    @GetMapping("/produtos/estoques-minimos")
    @PreAuthorize("hasAuthority('CADASTRO_PRODUTO_CONSULTAR')")
    public Map<Long, java.math.BigDecimal> estoquesMinimos(@RequestParam List<Long> ids) {
        if (ids.size() > LIMITE_IDS) {
            throw new BusinessException(ErroComumCode.PARAMETRO_INVALIDO, "No máximo " + LIMITE_IDS + " ids por chamada");
        }
        Map<Long, java.math.BigDecimal> minimos = new LinkedHashMap<>();
        produtoRepository.findAllById(ids).forEach(p -> {
            if (p.getEstoqueMinimo() != null) {
                minimos.put(p.getId(), p.getEstoqueMinimo());
            }
        });
        return minimos;
    }

    @Operation(summary = "Nomes de clientes em lote")
    @GetMapping("/clientes/nomes")
    @PreAuthorize("hasAuthority('CADASTRO_CLIENTE_CONSULTAR')")
    public Map<Long, String> clientes(@RequestParam List<Long> ids) {
        return resolver(ids, clienteRepository::buscarNomes);
    }

    @Operation(summary = "Nomes de colaboradores em lote")
    @GetMapping("/colaboradores/nomes")
    @PreAuthorize("hasAuthority('CADASTRO_COLABORADOR_CONSULTAR')")
    public Map<Long, String> colaboradores(@RequestParam List<Long> ids) {
        return resolver(ids, colaboradorRepository::buscarNomes);
    }

    @Operation(summary = "Nomes de fornecedores em lote")
    @GetMapping("/fornecedores/nomes")
    @PreAuthorize("hasAuthority('CADASTRO_FORNECEDOR_CONSULTAR')")
    public Map<Long, String> fornecedores(@RequestParam List<Long> ids) {
        return resolver(ids, fornecedorRepository::buscarNomes);
    }

    @Operation(summary = "Nomes de empresas/filiais em lote")
    @GetMapping("/empresas/nomes")
    @PreAuthorize("hasAuthority('CADASTRO_EMPRESA_CONSULTAR')")
    public Map<Long, String> empresas(@RequestParam List<Long> ids) {
        return resolver(ids, empresaRepository::buscarNomes);
    }

    private Map<Long, String> resolver(List<Long> ids, Function<List<Long>, List<NomeItem>> busca) {
        if (ids.size() > LIMITE_IDS) {
            throw new BusinessException(ErroComumCode.PARAMETRO_INVALIDO, "No máximo " + LIMITE_IDS + " ids por chamada");
        }
        Map<Long, String> nomes = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            busca.apply(ids).forEach(item -> nomes.put(item.id(), item.nome()));
        }
        return nomes;
    }
}
