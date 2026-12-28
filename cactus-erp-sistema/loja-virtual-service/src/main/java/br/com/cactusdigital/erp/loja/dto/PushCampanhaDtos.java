package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.TipoAutomacaoPush;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class PushCampanhaDtos {

    private PushCampanhaDtos() {}

    /** {@code agendadaPara} nula envia agora (respeitada a janela de silêncio). */
    public record Nova(@NotBlank @Size(max = 100) String titulo, @NotBlank @Size(max = 250) String texto,
            @Size(max = 500) @Pattern(regexp = "^(https://|/).*") String imagemUrl,
            @NotNull @Pattern(regexp = "PRODUTO|CATEGORIA|PROMOCAO|CUPOM|NENHUM") String destinoTipo, Long destinoId,
            @NotNull @Pattern(regexp = "TODOS|COMPRARAM|INATIVOS|TICKET_MEDIO|CATEGORIA|BAIRRO") String segmento,
            @Size(max = 80) String segmentoValor, Instant agendadaPara) {}

    public record Campanha(Long id, String titulo, String texto, String destinoTipo, Long destinoId, String segmento,
            String segmentoValor, Instant agendadaPara, String situacao, Instant enviadaEm, int destinatarios,
            long enviados, long falhas, long abertos, long pedidos, BigDecimal receita, long descadastros) {}

    public record Limites(@Min(1) @Max(20) int porDia, @Min(1) @Max(100) int porSemana,
            @Min(0) @Max(23) int silencioDe, @Min(0) @Max(23) int silencioAte) {}

    public record Automacao(TipoAutomacaoPush tipo, boolean ativa, String titulo, String texto, int prazo, long enviados,
            long abertos) {}

    public record ConfigAutomacao(boolean ativa, @NotBlank @Size(max = 100) String titulo,
            @NotBlank @Size(max = 250) String texto, @Min(1) @Max(365) int prazo) {}

    public record Teste(@NotBlank String email) {}
}
