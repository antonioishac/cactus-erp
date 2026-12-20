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

@Tag(name = "Vitrine institucional", description = "Público: SEO, menus e páginas")
@RestController
@RequestMapping("/api/v1/vitrine/{subdominio}")
@RequiredArgsConstructor
public class VitrineInstitucionalController {

    private final VitrineService vitrine;
    private final ConfiguracaoLojaService configuracao;
    private final MenuLojaService menus;
    private final PaginaLojaService paginas;
    private final ConfigPagamentoService pagamentoConfig;
    private final br.com.cactusdigital.erp.loja.repository.PaginaLojaRepository paginaRepository;

    @Operation(summary = "SEO, retirada, menus e páginas ativas da loja")
    @GetMapping("/institucional")
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public VitrineInstitucional institucional(@PathVariable String subdominio) {
        Long lojaId = vitrine.lojaAtiva(subdominio).getId();
        var c = configuracao.da(lojaId);
        var pagamento = pagamentoConfig.da(lojaId);
        var lista = paginaRepository.findByLojaIdOrderByTituloAsc(lojaId).stream()
                .filter(p -> p.getSituacao() == br.com.cactusdigital.erp.common.domain.Situacao.ATIVO)
                .map(p -> new PaginaResumo(p.getSlug(), p.getTitulo())).toList();
        return new VitrineInstitucional(c.getSeoTitulo(), c.getSeoDescricao(), c.getSeoPalavras(), c.isIndexavel(), c.getGoogleAnalyticsId(),
                c.getMetaPixelId(), c.isRetiradaAtiva(), c.getRetiradaEndereco(), c.getRetiradaPrazoHoras(), c.getRetiradaInstrucoes(),
                pagamento.isPixAtivo(), pagamento.isCartaoAtivo(), pagamento.isBoletoAtivo(), menus.ativos(lojaId), lista);
    }

    @Operation(summary = "Página institucional ativa pelo slug")
    @GetMapping("/paginas/{slug}")
    public PaginaResponse pagina(@PathVariable String subdominio, @PathVariable String slug) {
        return paginas.daVitrine(subdominio, slug);
    }
}
