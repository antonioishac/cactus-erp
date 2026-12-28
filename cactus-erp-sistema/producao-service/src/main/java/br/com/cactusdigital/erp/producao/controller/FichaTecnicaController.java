package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.producao.dto.FichaRequest;
import br.com.cactusdigital.erp.producao.dto.FichaResponse;
import br.com.cactusdigital.erp.producao.entity.TipoFicha;
import br.com.cactusdigital.erp.producao.service.FichaTecnicaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Ficha técnica", description = "Lista de insumos (BOM) multinível, com rendimento, perda, versão e vigência")
@RestController
@RequestMapping("/api/v1/fichas")
@RequiredArgsConstructor
public class FichaTecnicaController {

    private final FichaTecnicaService service;
    private final br.com.cactusdigital.erp.producao.service.OndeUsadoService ondeUsado;

    @Operation(summary = "Onde é usado: produtos que consomem o insumo, direta ou indiretamente")
    @GetMapping("/onde-usado")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public java.util.List<br.com.cactusdigital.erp.producao.dto.OndeUsadoResponse> ondeUsado(@RequestParam Long empresaId,
            @RequestParam Long produtoId) {
        return ondeUsado.consultar(empresaId, produtoId);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public PageResponse<FichaResponse> listar(@RequestParam Long empresaId, @RequestParam(required = false) Long produtoId,
            @RequestParam(required = false) TipoFicha tipo, @RequestParam(required = false) Situacao situacao,
            @RequestParam(required = false) String descricao,
            @PageableDefault(sort = {"descricao", "versao"}, direction = Sort.Direction.ASC) Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, produtoId, tipo, situacao, descricao, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public FichaResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<FichaResponse> criar(@Valid @RequestBody FichaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.criar(request));
    }

    @Operation(summary = "Reenviar ao estoque a composição de todas as fichas de montagem na venda")
    @PostMapping("/republicar-montagem")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public Map<String, Integer> republicarMontagem(@RequestParam Long empresaId) {
        return Map.of("produtos", service.republicarMontagem(empresaId));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public FichaResponse atualizar(@PathVariable Long id, @Valid @RequestBody FichaRequest request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Criar a próxima versão a partir desta")
    @PostMapping("/{id}/nova-versao")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<FichaResponse> novaVersao(@PathVariable Long id) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.novaVersao(id));
    }

    @PatchMapping("/{id}/situacao")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public FichaResponse alterarSituacao(@PathVariable Long id, @RequestParam Situacao valor) {
        return service.alterarSituacao(id, valor);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        service.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
