package br.com.cactusdigital.erp.loja.controller;

import br.com.cactusdigital.erp.common.rest.PageResponse;
import br.com.cactusdigital.erp.loja.dto.GerarMensalidadesResponse;
import br.com.cactusdigital.erp.loja.dto.MensalidadeResponse;
import br.com.cactusdigital.erp.loja.entity.SituacaoMensalidade;
import br.com.cactusdigital.erp.loja.service.MensalidadeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Mensalidades", description = "Cobrança mensal do plano da loja: o lojista vê as suas; gerar e dar baixa é da plataforma")
@RestController
@RequestMapping("/api/v1/mensalidades")
@RequiredArgsConstructor
public class MensalidadeController {

    private final MensalidadeService service;

    @Operation(summary = "Listar mensalidades", description = "Filtra por lojaId e situação; o lojista só enxerga a própria loja")
    @GetMapping
    @PreAuthorize("hasAuthority('LOJA_CONSULTAR')")
    public PageResponse<MensalidadeResponse> listar(@RequestParam(required = false) Long lojaId,
                                                    @RequestParam(required = false) SituacaoMensalidade situacao,
                                                    Pageable pageable) {
        return PageResponse.of(service.listar(lojaId, situacao, pageable));
    }

    @Operation(summary = "Gerar as mensalidades de uma competência (AAAA-MM)",
            description = "Uma por loja ativa com plano pago; repetir não duplica. Só a plataforma")
    @PostMapping("/gerar")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public GerarMensalidadesResponse gerar(@RequestParam YearMonth competencia) {
        return service.gerar(competencia);
    }

    @Operation(summary = "Dar baixa (mensalidade paga)", description = "Só a plataforma; reativa a loja suspensa que ficar em dia")
    @PatchMapping("/{id}/pagamento")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public MensalidadeResponse baixar(@PathVariable Long id,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataPagamento) {
        return service.baixar(id, dataPagamento);
    }

    @Operation(summary = "Cancelar mensalidade aberta")
    @PatchMapping("/{id}/cancelamento")
    @PreAuthorize("hasAuthority('LOJA_GERENCIAR')")
    public MensalidadeResponse cancelar(@PathVariable Long id) {
        return service.cancelar(id);
    }
}
