package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.*;
import br.com.cactusdigital.erp.loja.entity.PosicaoMenu;
import br.com.cactusdigital.erp.loja.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Configuração da loja", description = "SEO, domínio, retirada e e-mails")
@RestController
@RequestMapping("/api/v1/lojas/{lojaId}/configuracao")
@RequiredArgsConstructor
public class ConfiguracaoLojaController {

    private final ConfiguracaoLojaService service;
    private final ModeloEmailLojaService modeloService;
    private final br.com.cactusdigital.erp.loja.service.FuncionamentoService funcionamentoService;
    private final br.com.cactusdigital.erp.loja.service.EntregaService entregaService;

    @Operation(summary = "Horário de funcionamento e 'fechar agora'")
    @GetMapping("/horarios")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public br.com.cactusdigital.erp.loja.dto.FuncionamentoDto horarios(@PathVariable Long lojaId) {
        return funcionamentoService.consultar(lojaId);
    }

    @Operation(summary = "Salvar horários (substitui todos); sem turnos = sempre aberta")
    @PutMapping("/horarios")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public br.com.cactusdigital.erp.loja.dto.FuncionamentoDto salvarHorarios(@PathVariable Long lojaId,
            @Valid @RequestBody br.com.cactusdigital.erp.loja.dto.FuncionamentoDto request) {
        return funcionamentoService.salvar(lojaId, request);
    }

    @Operation(summary = "Delivery: pedido mínimo, tempos e taxa por bairro")
    @GetMapping("/entrega")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public br.com.cactusdigital.erp.loja.dto.EntregaDto entrega(@PathVariable Long lojaId) {
        return entregaService.consultar(lojaId);
    }

    @Operation(summary = "Salvar as regras de delivery (substitui tudo)")
    @PutMapping("/entrega")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public br.com.cactusdigital.erp.loja.dto.EntregaDto salvarEntrega(@PathVariable Long lojaId, @Valid @RequestBody br.com.cactusdigital.erp.loja.dto.EntregaDto request) {
        return entregaService.salvar(lojaId, request);
    }

    @Operation(summary = "Textos de e-mail por evento, com o padrão de cada um")
    @GetMapping("/modelos-email")
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public List<ModeloEmailResponse> modelosEmail(@PathVariable Long lojaId) {
        return modeloService.listar(lojaId);
    }

    @Operation(summary = "Salvar textos de e-mail; assunto e texto vazios voltam ao padrão")
    @PutMapping("/modelos-email")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public List<ModeloEmailResponse> salvarModelosEmail(@PathVariable Long lojaId,
            @RequestBody List<@Valid ModeloEmailRequest> modelos) {
        return modeloService.salvar(lojaId, modelos);
    }

    @Operation(summary = "Configuração da loja (painel)")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public Configuracao consultar(@PathVariable Long lojaId) {
        return service.consultar(lojaId);
    }

    @Operation(summary = "Salvar a configuração; campo vazio limpa")
    @PutMapping
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public Configuracao salvar(@PathVariable Long lojaId, @Valid @RequestBody Configuracao request) {
        return service.salvar(lojaId, request);
    }
}
