package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.estoque.dto.ReservaRequest;
import br.com.cactusdigital.erp.estoque.dto.ReservaResponse;
import br.com.cactusdigital.erp.estoque.entity.OrigemReserva;
import br.com.cactusdigital.erp.estoque.service.ReservaEstoqueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Reserva de Estoque", description = "Saldo comprometido por origem; o consumo é a saída em /movimentos "
        + "com reservaTipo e reservaOrigemId")
@RestController
@RequestMapping("/api/v1/reservas")
@RequiredArgsConstructor
public class ReservaEstoqueController {

    private final ReservaEstoqueService service;

    @Operation(summary = "Listar reservas")
    @GetMapping
    @PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
    public PageResponse<ReservaResponse> listar(
            @RequestParam(required = false) Long produtoId, @RequestParam(required = false) Long depositoId,
            @RequestParam(required = false) OrigemReserva origemTipo, @RequestParam(required = false) Long origemId,
            @RequestParam(defaultValue = "true") boolean soAtivas, Pageable pageable) {
        return PageResponse.of(service.listar(produtoId, depositoId, origemTipo, origemId, soAtivas, pageable));
    }

    @Operation(summary = "Reservar (substitui as reservas da origem; idempotente)")
    @PutMapping("/{origemTipo}/{origemId}")
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public List<ReservaResponse> reservar(@PathVariable OrigemReserva origemTipo, @PathVariable Long origemId,
            @Valid @RequestBody ReservaRequest request) {
        return repetindo(() -> service.reservar(origemTipo, origemId, request));
    }

    @Operation(summary = "Liberar as reservas da origem (idempotente)")
    @DeleteMapping("/{origemTipo}/{origemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('ESTOQUE_MOVIMENTAR')")
    public void liberar(@PathVariable OrigemReserva origemTipo, @PathVariable Long origemId) {
        repetindo(() -> {
            service.liberar(origemTipo, origemId);
            return null;
        });
    }

    /** Mesma corrida do movimento (chave única ou deadlock): repetir em nova transação resolve. */
    private static <T> T repetindo(Supplier<T> acao) {
        for (int tentativa = 1; ; tentativa++) {
            try {
                return acao.get();
            } catch (DataIntegrityViolationException | ConcurrencyFailureException concorrencia) {
                if (tentativa >= 5) {
                    throw concorrencia;
                }
            }
        }
    }
}
