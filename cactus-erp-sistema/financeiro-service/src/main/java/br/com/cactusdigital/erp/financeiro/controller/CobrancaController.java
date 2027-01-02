package br.com.cactusdigital.erp.financeiro.controller;

import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.ItemFila;
import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.RegistroRequest;
import br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.RegistroResponse;
import br.com.cactusdigital.erp.financeiro.service.CobrancaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Cobrança", description = "Régua de cobrança interna sobre títulos a receber vencidos")
@RestController
@RequestMapping("/api/v1/cobranca")
@RequiredArgsConstructor
public class CobrancaController {

    private final CobrancaService service;
    private final br.com.cactusdigital.erp.financeiro.service.CobrancaDocumentoService documentoService;

    @PostMapping("/titulos/{id}/email")
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public RegistroResponse email(@PathVariable Long id,
            @Valid @RequestBody br.com.cactusdigital.erp.financeiro.dto.CobrancaDtos.EmailRequest request) {
        return documentoService.enviarCobranca(id, request.destinatario(), request.mensagem());
    }

    @GetMapping("/fila")
    @PreAuthorize("hasAuthority('FINANCEIRO_CONSULTAR')")
    public List<ItemFila> fila(@RequestParam Long empresaId) {
        return service.fila(empresaId, LocalDate.now());
    }

    @GetMapping("/titulos/{id}/registros")
    @PreAuthorize("hasAuthority('FINANCEIRO_CONSULTAR')")
    public List<RegistroResponse> historico(@PathVariable Long id) {
        return service.historico(id);
    }

    @PostMapping("/titulos/{id}/registros")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('FINANCEIRO_LANCAR')")
    public RegistroResponse registrar(@PathVariable Long id, @Valid @RequestBody RegistroRequest request) {
        return service.registrar(id, request);
    }
}
