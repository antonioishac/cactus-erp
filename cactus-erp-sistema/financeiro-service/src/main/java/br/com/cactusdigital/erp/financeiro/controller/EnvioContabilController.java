package br.com.cactusdigital.erp.financeiro.controller;

import br.com.cactusdigital.erp.common.outbox.DespachanteContabil;
import br.com.cactusdigital.erp.common.outbox.EnvioContabilControllerBase;
import br.com.cactusdigital.erp.common.outbox.OutboxContabilRepositorio;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Envios Contábeis", description = "Outbox dos eventos enviados ao contabilidade-service")
@RestController
public class EnvioContabilController extends EnvioContabilControllerBase {

    public EnvioContabilController(OutboxContabilRepositorio repositorio, DespachanteContabil despachante) {
        super(repositorio, despachante);
    }
}
