package br.com.cactusdigital.erp.compras.controller;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.compras.dto.ConfirmarImportacaoNfeRequest;
import br.com.cactusdigital.erp.compras.dto.DeParaResponse;
import br.com.cactusdigital.erp.compras.dto.ImportacaoNfeResponse;
import br.com.cactusdigital.erp.compras.dto.ImportacaoNfeResumoResponse;
import br.com.cactusdigital.erp.compras.dto.VincularItemNfeRequest;
import br.com.cactusdigital.erp.compras.dto.VincularPedidoNfeRequest;
import br.com.cactusdigital.erp.compras.entity.SituacaoImportacaoNfe;
import br.com.cactusdigital.erp.compras.exception.ComprasErrorCode;
import br.com.cactusdigital.erp.compras.service.EntradaNfeService;
import br.com.cactusdigital.erp.compras.service.ImportacaoNfeService;
import br.com.cactusdigital.erp.compras.service.NfeXmlParser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Entrada por NF-e", description = "Importa o XML do fornecedor, confere e só então gera estoque e contas a pagar")
@RestController
@RequestMapping("/api/v1/importacoes-nfe")
@RequiredArgsConstructor
public class ImportacaoNfeController {

    private final ImportacaoNfeService service;
    private final EntradaNfeService entradaService;

    @GetMapping
    @PreAuthorize("hasAuthority('COMPRAS_CONSULTAR')")
    public PageResponse<ImportacaoNfeResumoResponse> listar(@RequestParam(required = false) Long empresaId,
            @RequestParam(required = false) SituacaoImportacaoNfe situacao, @RequestParam(required = false) String busca,
            @PageableDefault(sort = "dataCriacao", direction = Sort.Direction.DESC) Pageable pageable) {
        return PageResponse.of(service.listar(empresaId, situacao, busca, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('COMPRAS_CONSULTAR')")
    public ImportacaoNfeResponse buscar(@PathVariable Long id) {
        return service.buscarPorId(id);
    }

    @Operation(summary = "Importar o XML (nfeProc, até 2 MB) e montar a prévia")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public ImportacaoNfeResponse importar(@RequestParam Long empresaId, @RequestPart("arquivo") MultipartFile arquivo)
            throws IOException {
        if (arquivo.getSize() > NfeXmlParser.TAMANHO_MAXIMO) {
            throw new BusinessException(ComprasErrorCode.NFE_XML_INVALIDO, "Arquivo maior que 2 MB");
        }
        return service.importar(empresaId, arquivo.getBytes());
    }

    @Operation(summary = "Importar uma NF-e já recebida pela distribuição DF-e")
    @PostMapping("/dfe/{documentoId}")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public ImportacaoNfeResponse importarDoDfe(@PathVariable Long documentoId) {
        return service.importarDoDfe(documentoId);
    }

    @Operation(summary = "Refazer o casamento de fornecedor e produtos")
    @PostMapping("/{id}/revincular")
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public ImportacaoNfeResponse revincular(@PathVariable Long id) {
        return service.revincular(id);
    }

    @PutMapping("/{id}/itens/{itemId}")
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public ImportacaoNfeResponse vincularItem(@PathVariable Long id, @PathVariable Long itemId,
            @Valid @RequestBody VincularItemNfeRequest request) {
        return service.vincularItem(id, itemId, request);
    }

    @PutMapping("/{id}/itens/{itemId}/lotes")
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public ImportacaoNfeResponse informarLotes(@PathVariable Long id, @PathVariable Long itemId,
            @Valid @RequestBody br.com.cactusdigital.erp.compras.dto.LotesItemNfeRequest request) {
        return service.informarLotes(id, itemId, request);
    }

    @PutMapping("/{id}/pedido")
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public ImportacaoNfeResponse vincularPedido(@PathVariable Long id, @RequestBody VincularPedidoNfeRequest request) {
        return service.vincularPedido(id, request.pedidoId());
    }

    @Operation(summary = "Descartar uma prévia ainda não confirmada")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public void descartar(@PathVariable Long id) {
        service.descartar(id);
    }

    @Operation(summary = "Confirmar: entrada no estoque, custo, lotes, contas a pagar e baixa do pedido (saga)")
    @PostMapping("/{id}/confirmar")
    @PreAuthorize("hasAuthority('COMPRAS_RECEBER')")
    public ImportacaoNfeResponse confirmar(@PathVariable Long id,
            @Valid @RequestBody ConfirmarImportacaoNfeRequest request, @AuthenticationPrincipal Jwt jwt) {
        return entradaService.confirmar(id, request, jwt.getClaim("usuarioId"));
    }

    @Operation(summary = "Estornar a entrada: devolve o estoque, cancela os títulos e reabre o pedido")
    @PostMapping("/{id}/estornar")
    @PreAuthorize("hasAuthority('COMPRAS_GERENCIAR')")
    public ImportacaoNfeResponse estornar(@PathVariable Long id) {
        return entradaService.estornar(id);
    }

    @Operation(summary = "De-para lembrado (código do fornecedor x produto)")
    @GetMapping("/de-para")
    @PreAuthorize("hasAuthority('COMPRAS_CONSULTAR')")
    public PageResponse<DeParaResponse> listarDePara(@RequestParam(required = false) Long fornecedorId, Pageable pageable) {
        return PageResponse.of(service.listarDePara(fornecedorId, pageable));
    }

    @DeleteMapping("/de-para/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('COMPRAS_GERENCIAR')")
    public void excluirDePara(@PathVariable Long id) {
        service.excluirDePara(id);
    }
}
