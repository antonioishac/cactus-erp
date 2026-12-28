package br.com.cactusdigital.erp.financeiro.controller;

import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.GerarRequest;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.GerarResponse;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.Request;
import br.com.cactusdigital.erp.financeiro.dto.TituloRecorrenteDtos.Response;
import br.com.cactusdigital.erp.financeiro.service.TituloRecorrenteService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Lançamentos Recorrentes", description = "Modelos mensais que geram contas a pagar/receber")
@RestController
@RequestMapping("/api/v1/titulos-recorrentes")
@RequiredArgsConstructor
public class TituloRecorrenteController {

    private final TituloRecorrenteService service;

    @GetMapping
    @PreAuthorize("hasAuthority('FINANCEIRO_CONSULTAR')")
    public List<Response> listar(@RequestParam Long empresaId) {
        return service.listar(empresaId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public Response criar(@Valid @RequestBody Request request) {
        return service.criar(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public Response atualizar(@PathVariable Long id, @Valid @RequestBody Request request) {
        return service.atualizar(id, request);
    }

    @PostMapping("/gerar")
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public GerarResponse gerar(@Valid @RequestBody GerarRequest request) {
        return service.gerar(request);
    }
}
