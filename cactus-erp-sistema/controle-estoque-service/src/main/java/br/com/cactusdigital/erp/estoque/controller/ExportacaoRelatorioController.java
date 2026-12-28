package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import br.com.cactusdigital.erp.common.report.PermissaoCusto;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import br.com.cactusdigital.erp.common.report.ReportHttpSupport;
import br.com.cactusdigital.erp.estoque.dto.CentralRelatorioRequest;
import br.com.cactusdigital.erp.estoque.entity.ExportacaoRelatorio;
import br.com.cactusdigital.erp.estoque.entity.ExportacaoRelatorio.Frequencia;
import br.com.cactusdigital.erp.estoque.repository.ExportacaoRelatorioRepository;
import br.com.cactusdigital.erp.estoque.repository.ExportacaoRelatorioRepository.Resumo;
import br.com.cactusdigital.erp.estoque.service.CentralRelatorioService.Modelo;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

/** Exportações em segundo plano e agendadas; cada usuário só enxerga as próprias, na empresa ativa. */
@Tag(name = "Exportações de relatório — Estoque")
@RestController
@RequestMapping("/api/v1/relatorios/exportacoes")
@PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
@RequiredArgsConstructor
public class ExportacaoRelatorioController {

    private static final int LIMITE = 20;

    private final ExportacaoRelatorioRepository repository;
    private final ObjectMapper json;

    public record ExportacaoRequest(@NotNull Modelo modelo, @NotNull ReportFormat formato,
            @NotNull CentralRelatorioRequest pedido, Frequencia frequencia) {
    }

    @GetMapping
    public List<Resumo> listar(@AuthenticationPrincipal Jwt jwt) {
        return repository.findByEmpresaIdAndUsuarioIdOrderByIdDesc(claim(jwt, "empresaId"), claim(jwt, "usuarioId"));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void criar(@Valid @RequestBody ExportacaoRequest pedido, @AuthenticationPrincipal Jwt jwt,
            Authentication autenticacao) {
        Long empresaId = claim(jwt, "empresaId");
        Long usuarioId = claim(jwt, "usuarioId");
        if (repository.countByEmpresaIdAndUsuarioId(empresaId, usuarioId) >= LIMITE) {
            throw invalido("Limite de " + LIMITE + " exportações: exclua alguma antes de pedir outra.");
        }
        String filtros = json.writeValueAsString(pedido.pedido());
        if (filtros.length() > 4000) {
            throw invalido("Filtros grandes demais para exportar em segundo plano.");
        }
        ExportacaoRelatorio e = new ExportacaoRelatorio();
        e.setEmpresaId(empresaId);
        e.setUsuarioId(usuarioId);
        e.setModelo(pedido.modelo().name());
        e.setFormato(pedido.formato());
        e.setPedido(filtros);
        e.setComCusto(PermissaoCusto.podeVer(autenticacao));
        e.setFrequencia(pedido.frequencia());
        e.setProximaExecucao(Instant.now());
        repository.save(e);
    }

    @GetMapping("/{id}/arquivo")
    public ResponseEntity<byte[]> arquivo(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
            Authentication autenticacao) {
        ExportacaoRelatorio e = minha(id, jwt);
        if (e.isComCusto() && !PermissaoCusto.podeVer(autenticacao)) {
            throw new AccessDeniedException("Arquivo contém custos");
        }
        if (e.getConteudo() == null) {
            throw invalido("Arquivo ainda não disponível.");
        }
        return ReportHttpSupport.download(e.getConteudo(), e.getFormato(),
                e.getModelo().toLowerCase(Locale.ROOT).replace('_', '-'));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        repository.delete(minha(id, jwt));
    }

    private ExportacaoRelatorio minha(Long id, Jwt jwt) {
        return repository.findByIdAndEmpresaIdAndUsuarioId(id, claim(jwt, "empresaId"), claim(jwt, "usuarioId"))
                .orElseThrow(() -> new AccessDeniedException("Exportação de outro usuário"));
    }

    private static Long claim(Jwt jwt, String nome) {
        Number valor = jwt.getClaim(nome);
        if (valor == null) {
            throw invalido("Selecione uma empresa para exportar.");
        }
        return valor.longValue();
    }

    private static BusinessException invalido(String mensagem) {
        return new BusinessException(ErroComumCode.REQUISICAO_INVALIDA, mensagem);
    }
}
