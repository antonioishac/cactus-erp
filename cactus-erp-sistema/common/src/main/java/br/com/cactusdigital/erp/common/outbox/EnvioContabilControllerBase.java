package br.com.cactusdigital.erp.common.outbox;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Visão da outbox contábil; cada serviço de origem a publica estendendo com {@code @RestController}. */
@RequiredArgsConstructor
public abstract class EnvioContabilControllerBase {

    private final OutboxContabilRepositorio repositorio;
    private final DespachanteContabil despachante;

    @Operation(summary = "Envios à contabilidade (pendentes de entrega, enviados e recusados)")
    @GetMapping("/api/v1/envios-contabeis")
    @PreAuthorize("hasAuthority('CONTABIL_CONSULTAR')")
    public PageResponse<EnvioContabilResponse> listar(@RequestParam(name = "empresaId") Long empresaId,
            @RequestParam(name = "situacao", required = false) SituacaoEnvio situacao,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return repositorio.listar(empresaId, situacao, page, size);
    }

    @Operation(summary = "Reenviar agora um envio pendente ou recusado")
    @PostMapping("/api/v1/envios-contabeis/{id}/reenviar")
    @PreAuthorize("hasAuthority('CONTABIL_LANCAR')")
    public EnvioContabilResponse reenviar(@PathVariable(name = "id") Long id) {
        EscopoEmpresa.exigir(buscar(id).empresaId());
        repositorio.reabrir(id);
        despachante.despachar();
        return buscar(id);
    }

    private EnvioContabilResponse buscar(Long id) {
        return repositorio.buscar(id).orElseThrow(() -> NotFoundException.of("Envio contábil", id));
    }
}
