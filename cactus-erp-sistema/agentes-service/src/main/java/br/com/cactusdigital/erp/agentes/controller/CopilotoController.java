package br.com.cactusdigital.erp.agentes.controller;

import br.com.cactusdigital.erp.agentes.copiloto.CopilotoService;
import br.com.cactusdigital.erp.agentes.copiloto.PerguntaEstoqueService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/agentes/perguntar")
@RequiredArgsConstructor
@Tag(name = "Pergunte ao ERP", description = "Copiloto de consulta em linguagem natural (somente leitura)")
public class CopilotoController {

    public record PerguntaRequest(@NotBlank @Size(max = 1000) String pergunta) {
    }

    private final CopilotoService copiloto;
    private final PerguntaEstoqueService estoque;

    @PostMapping("/estoque")
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Perguntar ao estoque",
            description = "Consultas fixas, somente leitura, com a permissão do usuário. Sem IA, responde por regras.")
    public PerguntaEstoqueService.Resposta perguntarAoEstoque(@Valid @RequestBody PerguntaRequest pedido) {
        return estoque.perguntar(pedido.pergunta());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('AGENTES_CONSULTAR')")
    @Operation(summary = "Perguntar ao ERP",
            description = "Responde consultando indicadores com a permissão do próprio usuário. Exige a IA habilitada na empresa e conta tokens do mês.")
    public CopilotoService.Resposta perguntar(@Valid @RequestBody PerguntaRequest pedido) {
        return copiloto.perguntar(pedido.pergunta());
    }
}
