package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.TransformacaoRequest;
import br.com.cactusdigital.erp.estoque.dto.TransformacaoResponse;
import br.com.cactusdigital.erp.estoque.service.TransformacaoEstoqueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Desmontagem e fracionamento", description = "Um produto vira vários, levando o custo")
@RestController
@RequestMapping("/api/v1/transformacoes")
@RequiredArgsConstructor
public class TransformacaoEstoqueController {

    private final TransformacaoEstoqueService service;

    @Operation(summary = "Listar desmontagens e fracionamentos")
    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<TransformacaoResponse> listar(Pageable pageable) {
        return PageResponse.of(service.listar(pageable));
    }

    @Operation(summary = "Desmontar ou fracionar um produto")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public TransformacaoResponse transformar(@Valid @RequestBody TransformacaoRequest request,
            @AuthenticationPrincipal Jwt jwt) {
        // mesma corrida do primeiro saldo do produto tratada no lançamento de movimento
        for (int tentativa = 1; ; tentativa++) {
            try {
                return service.transformar(request, jwt.getClaim("usuarioId"));
            } catch (DataIntegrityViolationException | ConcurrencyFailureException concorrencia) {
                if (tentativa >= 5) {
                    throw concorrencia;
                }
            }
        }
    }
}
