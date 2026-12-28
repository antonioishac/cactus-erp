package br.com.cactusdigital.erp.os.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.os.dto.OsContratoRequest;
import br.com.cactusdigital.erp.os.dto.OsContratoResponse;
import br.com.cactusdigital.erp.os.service.OsContratoAgendamento;
import br.com.cactusdigital.erp.os.service.OsContratoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Contrato de OS", description = "Manutenção preventiva recorrente")
@RestController
@RequestMapping("/api/v1/os-contratos")
@RequiredArgsConstructor
public class OsContratoController {

    private final OsContratoService service;
    private final OsContratoAgendamento agendamento;

    @GetMapping
    @PreAuthorize("hasAuthority('OS_CONSULTAR')")
    public PageResponse<OsContratoResponse> listar(Pageable pageable) {
        return PageResponse.of(service.listar(pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('OS_GERENCIAR')")
    public OsContratoResponse criar(@Valid @RequestBody OsContratoRequest request) {
        return service.criar(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('OS_GERENCIAR')")
    public OsContratoResponse atualizar(@PathVariable Long id, @Valid @RequestBody OsContratoRequest request) {
        return service.atualizar(id, request);
    }

    @Operation(summary = "Abrir agora as OS dos contratos vencidos (o mesmo que roda diariamente)")
    @PostMapping("/gerar-vencidas")
    @PreAuthorize("hasAuthority('OS_GERENCIAR')")
    public Map<String, Integer> gerarVencidas() {
        return Map.of("geradas", agendamento.gerarVencidas());
    }
}
