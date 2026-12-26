package br.com.cactusdigital.erp.mobile.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.mobile.dto.*;
import br.com.cactusdigital.erp.mobile.entity.Tarefa;
import br.com.cactusdigital.erp.mobile.service.TarefaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/tarefas")
@Tag(name = "Tarefas da equipe", description = "Repor, contar e conferir entrada, na empresa do token")
public class TarefaController {

    private static final String EXECUTA = "hasAnyAuthority('ESTOQUE_CONSULTAR','COMPRAS_RECEBER')";
    private static final String GERENCIA = "hasAuthority('ESTOQUE_GERENCIAR')";

    private final TarefaService service;

    public TarefaController(TarefaService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize(EXECUTA)
    @Operation(summary = "Listar tarefas")
    public PageResponse<TarefaResponse> listar(@RequestParam(defaultValue = "PENDENTE") Tarefa.Status status,
            @PageableDefault(size = 30) Pageable pageable) {
        return PageResponse.of(service.listar(status, pageable));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(GERENCIA)
    @Operation(summary = "Criar tarefa")
    public TarefaResponse criar(@Valid @RequestBody TarefaRequest pedido) {
        return service.criar(pedido);
    }

    @PatchMapping("/{id}/responsavel")
    @PreAuthorize(GERENCIA)
    @Operation(summary = "Atribuir ou liberar")
    public TarefaResponse atribuir(@PathVariable Long id, @Valid @RequestBody AtribuirTarefaRequest pedido) {
        return service.atribuir(id, pedido);
    }

    @PatchMapping("/{id}/cancelamento")
    @PreAuthorize(GERENCIA)
    @Operation(summary = "Cancelar")
    public TarefaResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }

    @PatchMapping("/{id}/conclusao")
    @PreAuthorize(EXECUTA)
    @Operation(summary = "Concluir com leitura de código e foto opcional")
    public TarefaResponse concluir(@PathVariable Long id, @Valid @RequestBody ConcluirTarefaRequest pedido) {
        return service.concluir(id, pedido);
    }

    @GetMapping(value = "/{id}/foto", produces = MediaType.IMAGE_JPEG_VALUE)
    @PreAuthorize(EXECUTA)
    @Operation(summary = "Foto da conclusão")
    public byte[] foto(@PathVariable Long id) {
        return service.foto(id);
    }
}
