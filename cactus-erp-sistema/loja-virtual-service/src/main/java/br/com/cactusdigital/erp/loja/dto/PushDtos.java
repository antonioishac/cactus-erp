package br.com.cactusdigital.erp.loja.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Contrato do app de delivery (docs/claude/app-push-marketing.md). */
public final class PushDtos {

    private PushDtos() {}

    public record Registro(@NotBlank @Size(max = 512) String token,
            @NotNull @Pattern(regexp = "ANDROID|IOS") String plataforma, boolean aceitaMarketing) {}

    public record Dispositivo(Long dispositivoId, boolean aceitaMarketing) {}

    public record Preferencias(@NotBlank String token, boolean aceitaMarketing) {}

    public record Posse(@NotBlank String token) {}

    public record Acompanhar(@NotBlank String token, @NotBlank String carrinhoToken) {}

    public record Abertura(@NotNull Long dispositivoId, @NotBlank String token) {}

    public record Notificacao(Long id, String titulo, String texto, String imagemUrl, String destinoTipo, Long destinoId,
            Instant criadaEm, Instant lidaEm) {}
}
