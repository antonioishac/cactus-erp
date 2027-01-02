package br.com.cactusdigital.erp.fiscal.controller;

import br.com.cactusdigital.erp.fiscal.dto.DocumentoVendaOnlineDto;
import br.com.cactusdigital.erp.fiscal.service.PoliticaNfeLoja;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Documento da venda online", description = "NF-e ou NFC-e por empresa, loja e UF (interestadual é sempre NF-e)")
@RestController
@RequestMapping("/api/v1/documentos-venda-online")
@RequiredArgsConstructor
public class DocumentoVendaOnlineController {

    private final PoliticaNfeLoja politica;

    @Operation(summary = "Listar as preferências da empresa")
    @GetMapping
    @PreAuthorize("hasAuthority('FISCAL_CONSULTAR')")
    public List<DocumentoVendaOnlineDto> listar(@RequestParam Long empresaId) {
        return politica.listar(empresaId);
    }

    @Operation(summary = "Criar ou trocar a preferência de uma empresa/loja/UF")
    @PutMapping
    @PreAuthorize("hasAuthority('FISCAL_GERENCIAR')")
    public DocumentoVendaOnlineDto salvar(@Valid @RequestBody DocumentoVendaOnlineDto pedido) {
        return politica.salvar(pedido);
    }
}
