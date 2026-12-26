package br.com.cactusdigital.erp.estoque.controller;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ErroComumCode;
import br.com.cactusdigital.erp.estoque.entity.VisaoRelatorio;
import br.com.cactusdigital.erp.estoque.repository.VisaoRelatorioRepository;
import br.com.cactusdigital.erp.estoque.service.CentralRelatorioService.Modelo;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Visões pessoais ou da equipe (mesma empresa); só o dono altera ou exclui. */
@Tag(name = "Visões de relatório — Estoque")
@RestController
@RequestMapping("/api/v1/relatorios/visoes")
@PreAuthorize("hasAuthority('ESTOQUE_CONSULTAR')")
@RequiredArgsConstructor
public class VisaoRelatorioController {

    private final VisaoRelatorioRepository repository;

    public record VisaoRequest(@NotNull Modelo modelo, @NotBlank @Size(max = 80) String nome, boolean compartilhada,
            boolean favorita, @NotBlank @Size(max = 4000) String configuracao) {
    }

    public record VisaoResponse(Long id, String modelo, String nome, boolean compartilhada, boolean favorita,
            String configuracao, boolean minha) {
    }

    @GetMapping
    public List<VisaoResponse> listar(@AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = claim(jwt, "usuarioId");
        return repository.visiveis(claim(jwt, "empresaId"), usuarioId).stream()
                .map(v -> resposta(v, usuarioId)).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VisaoResponse criar(@Valid @RequestBody VisaoRequest pedido, @AuthenticationPrincipal Jwt jwt) {
        VisaoRelatorio visao = new VisaoRelatorio();
        visao.setEmpresaId(claim(jwt, "empresaId"));
        visao.setUsuarioId(claim(jwt, "usuarioId"));
        return salvar(visao, pedido);
    }

    @PutMapping("/{id}")
    public VisaoResponse alterar(@PathVariable Long id, @Valid @RequestBody VisaoRequest pedido,
            @AuthenticationPrincipal Jwt jwt) {
        return salvar(minha(id, jwt), pedido);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        repository.delete(minha(id, jwt));
    }

    private VisaoResponse salvar(VisaoRelatorio visao, VisaoRequest pedido) {
        visao.setModelo(pedido.modelo().name());
        visao.setNome(pedido.nome().trim());
        visao.setCompartilhada(pedido.compartilhada());
        visao.setFavorita(pedido.favorita());
        visao.setConfiguracao(pedido.configuracao());
        return resposta(repository.save(visao), visao.getUsuarioId());
    }

    private VisaoRelatorio minha(Long id, Jwt jwt) {
        return repository.findByIdAndEmpresaIdAndUsuarioId(id, claim(jwt, "empresaId"), claim(jwt, "usuarioId"))
                .orElseThrow(() -> new BusinessException(ErroComumCode.RECURSO_NAO_ENCONTRADO, "Visão não encontrada."));
    }

    private static VisaoResponse resposta(VisaoRelatorio v, Long usuarioId) {
        return new VisaoResponse(v.getId(), v.getModelo(), v.getNome(), v.isCompartilhada(), v.isFavorita(),
                v.getConfiguracao(), v.getUsuarioId().equals(usuarioId));
    }

    private static Long claim(Jwt jwt, String nome) {
        Number valor = jwt.getClaim(nome);
        if (valor == null) {
            throw new BusinessException(ErroComumCode.REQUISICAO_INVALIDA, "Selecione uma empresa para continuar.");
        }
        return valor.longValue();
    }
}
