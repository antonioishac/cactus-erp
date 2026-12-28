package br.com.cactusdigital.erp.producao.controller;

import br.com.cactusdigital.erp.producao.dto.CentroTrabalhoDto;
import br.com.cactusdigital.erp.producao.service.CentroTrabalhoService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Centros de trabalho", description = "Capacidade diária e custo por hora")
@RestController
@RequestMapping("/api/v1/centros-trabalho")
@RequiredArgsConstructor
public class CentroTrabalhoController {

    private final CentroTrabalhoService service;

    @GetMapping
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public List<CentroTrabalhoDto> listar(@RequestParam Long empresaId) {
        return service.listar(empresaId);
    }

    @GetMapping("/carga")
    @PreAuthorize("hasAuthority('PRODUCAO_CONSULTAR')")
    public List<br.com.cactusdigital.erp.producao.dto.CargaCentroDto> carga(@RequestParam Long empresaId) {
        br.com.cactusdigital.erp.common.security.EscopoEmpresa.exigir(empresaId);
        return service.carga(empresaId);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public ResponseEntity<CentroTrabalhoDto> criar(@Valid @RequestBody CentroTrabalhoDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.salvar(null, dto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PRODUCAO_GERENCIAR')")
    public CentroTrabalhoDto atualizar(@PathVariable Long id, @Valid @RequestBody CentroTrabalhoDto dto) {
        return service.salvar(id, dto);
    }
}
