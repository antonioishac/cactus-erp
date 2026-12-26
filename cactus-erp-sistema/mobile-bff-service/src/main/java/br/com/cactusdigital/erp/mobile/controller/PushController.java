package br.com.cactusdigital.erp.mobile.controller;

import br.com.cactusdigital.erp.mobile.dto.AssinaturaPushRequest;
import br.com.cactusdigital.erp.mobile.dto.ChavePushResponse;
import br.com.cactusdigital.erp.mobile.dto.PreferenciaPush;
import br.com.cactusdigital.erp.mobile.service.PushPreferenciaService;
import br.com.cactusdigital.erp.mobile.push.WebPushEnvio;
import br.com.cactusdigital.erp.mobile.service.PushAssinaturaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/push")
@Tag(name = "Push do celular", description = "Assinaturas de Web Push para avisar alertas com o sistema fechado")
public class PushController {

    private final PushAssinaturaService service;
    private final WebPushEnvio envio;

    private final PushPreferenciaService preferencias;

    public PushController(PushAssinaturaService service, WebPushEnvio envio, PushPreferenciaService preferencias) {
        this.preferencias = preferencias;
        this.service = service;
        this.envio = envio;
    }

    @GetMapping("/chave-publica")
    @Operation(summary = "Chave VAPID pública para o navegador assinar", description = "habilitado=false quando o servidor não tem as chaves.")
    public ChavePushResponse chavePublica() {
        return new ChavePushResponse(envio.habilitado(), envio.habilitado() ? envio.chavePublica() : null);
    }

    @GetMapping("/preferencias")
    @Operation(summary = "Preferências de notificação do usuário na empresa ativa")
    public PreferenciaPush preferencias() {
        return preferencias.consultar();
    }

    @PutMapping("/preferencias")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Salvar tipos, horário de silêncio e agrupamento")
    public void salvarPreferencias(@Valid @RequestBody PreferenciaPush pedido) {
        preferencias.salvar(pedido);
    }

    @PostMapping("/assinaturas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Registrar este navegador para receber push da empresa ativa")
    public void assinar(@Valid @RequestBody AssinaturaPushRequest pedido) {
        service.assinar(pedido);
    }

    @DeleteMapping("/assinaturas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Cancelar a assinatura deste navegador")
    public void cancelar(@RequestParam String endpoint) {
        service.cancelar(endpoint);
    }
}
