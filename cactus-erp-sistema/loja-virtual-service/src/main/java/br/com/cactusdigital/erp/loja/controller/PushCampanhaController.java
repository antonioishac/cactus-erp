package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.PushCampanhaDtos;
import br.com.cactusdigital.erp.loja.entity.TipoAutomacaoPush;
import br.com.cactusdigital.erp.loja.service.PushAutomacaoService;
import br.com.cactusdigital.erp.loja.service.PushCampanhaService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Campanhas de push")
@RestController
@RequestMapping("/api/v1/lojas/{lojaId}/push")
@RequiredArgsConstructor
public class PushCampanhaController {

    private final PushCampanhaService service;
    private final PushAutomacaoService automacoes;

    @GetMapping("/automacoes")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<PushCampanhaDtos.Automacao> automacoes(@PathVariable Long lojaId) {
        return automacoes.listar(lojaId);
    }

    @PutMapping("/automacoes/{tipo}")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PushCampanhaDtos.Automacao salvarAutomacao(@PathVariable Long lojaId, @PathVariable TipoAutomacaoPush tipo,
            @Valid @RequestBody PushCampanhaDtos.ConfigAutomacao request) {
        return automacoes.salvar(lojaId, tipo, request);
    }

    @GetMapping("/campanhas")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<PushCampanhaDtos.Campanha> listar(@PathVariable Long lojaId) {
        return service.listar(lojaId);
    }

    @PostMapping("/campanhas")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PushCampanhaDtos.Campanha criar(@PathVariable Long lojaId, @Valid @RequestBody PushCampanhaDtos.Nova request) {
        return service.criar(lojaId, request);
    }

    @PostMapping("/campanhas/{id}/cancelar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public void cancelar(@PathVariable Long lojaId, @PathVariable Long id) {
        service.cancelar(lojaId, id);
    }

    @PostMapping("/campanhas/{id}/testar")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public int testar(@PathVariable Long lojaId, @PathVariable Long id, @Valid @RequestBody PushCampanhaDtos.Teste request) {
        return service.testar(lojaId, id, request.email());
    }

    @GetMapping("/limites")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PushCampanhaDtos.Limites limites(@PathVariable Long lojaId) {
        return service.limites(lojaId);
    }

    @PutMapping("/limites")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public PushCampanhaDtos.Limites salvarLimites(@PathVariable Long lojaId, @Valid @RequestBody PushCampanhaDtos.Limites request) {
        return service.salvarLimites(lojaId, request);
    }
}
