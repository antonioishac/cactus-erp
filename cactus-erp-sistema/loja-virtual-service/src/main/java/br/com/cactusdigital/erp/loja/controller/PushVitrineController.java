package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.PushDtos;
import br.com.cactusdigital.erp.loja.service.PushService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Push do app (público)")
@RestController
@RequestMapping("/api/v1/vitrine/{subdominio}/push")
@RequiredArgsConstructor
public class PushVitrineController {

    private final PushService service;

    @PostMapping("/dispositivos")
    public PushDtos.Dispositivo registrar(@PathVariable String subdominio,
            @RequestHeader(value = "X-Sessao-Cliente", required = false) String sessao,
            @Valid @RequestBody PushDtos.Registro request) {
        return service.registrar(subdominio, sessao, request);
    }

    @PutMapping("/dispositivos/{id}/preferencias")
    public PushDtos.Dispositivo preferencias(@PathVariable String subdominio, @PathVariable Long id,
            @Valid @RequestBody PushDtos.Preferencias request) {
        return service.preferencias(subdominio, id, request);
    }

    @PostMapping("/dispositivos/{id}/pedidos")
    public ResponseEntity<Void> acompanhar(@PathVariable String subdominio, @PathVariable Long id,
            @Valid @RequestBody PushDtos.Acompanhar request) {
        service.acompanhar(subdominio, id, request.token(), request.carrinhoToken());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/dispositivos/{id}")
    public ResponseEntity<Void> desligar(@PathVariable String subdominio, @PathVariable Long id,
            @Valid @RequestBody PushDtos.Posse request) {
        service.desligar(subdominio, id, request.token());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/notificacoes")
    public List<PushDtos.Notificacao> central(@PathVariable String subdominio, @RequestParam Long dispositivoId,
            @RequestParam String token) {
        return service.central(subdominio, dispositivoId, token);
    }

    @PostMapping("/notificacoes/{id}/aberta")
    public ResponseEntity<Void> aberta(@PathVariable String subdominio, @PathVariable Long id,
            @Valid @RequestBody PushDtos.Abertura request) {
        service.aberta(subdominio, id, request);
        return ResponseEntity.noContent().build();
    }
}
