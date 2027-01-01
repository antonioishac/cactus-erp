package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.loja.entity.PapelUsuarioLoja;
import br.com.cactusdigital.erp.loja.entity.PosicaoMenu;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

/** Contratos do painel de administração da loja (configuração, páginas, menus, frete próprio, equipe e listas operacionais). */
public final class LojaAdminDto {

    private LojaAdminDto() {
    }

    public record Configuracao(
            @Size(max = 70) String seoTitulo, @Size(max = 160) String seoDescricao, @Size(max = 255) String seoPalavras,
            Boolean indexavel, @Size(max = 30) String googleAnalyticsId, @Size(max = 30) String metaPixelId,
            @Size(max = 120) @Pattern(regexp = "^$|^[a-z0-9]([a-z0-9.-]*[a-z0-9])?\\.[a-z]{2,}$", message = "domínio inválido (ex.: www.minhaloja.com.br)") String dominioProprio,
            Boolean retiradaAtiva, @Size(max = 300) String retiradaEndereco, @Min(0) @Max(720) Integer retiradaPrazoHoras,
            @Size(max = 300) String retiradaInstrucoes,
            @Size(max = 80) String emailRemetenteNome, @Email @Size(max = 120) String emailResponderPara,
            @Email @Size(max = 120) String emailCopiaLojista, @Size(max = 500) String emailAssinatura,
            Boolean emailAvisoNovoPedido, Boolean emailConfirmacaoCliente, Boolean emailEnvioCliente, Boolean emailCarrinhoAbandonado,
            Boolean avaliacaoExigeAprovacao) {
    }

    /** Assunto/texto vazios voltam ao padrão. Assunto não aceita quebra de linha nem outro caractere de controle. */
    public record ModeloEmailRequest(
            @NotNull br.com.cactusdigital.erp.loja.entity.EventoNotificacao evento,
            @Size(max = 150) @Pattern(regexp = "^[^\\p{Cc}\\u2028\\u2029]*$", message = "o assunto deve ter uma única linha") String assunto,
            @Size(max = 2000) String texto) {
    }

    public record ModeloEmailResponse(br.com.cactusdigital.erp.loja.entity.EventoNotificacao evento, String assunto, String texto,
            String assuntoPadrao, String textoPadrao) {
    }

    public record PaginaRequest(@NotNull Long lojaId,
            @NotBlank @Size(max = 80) @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "use minúsculas, números e hífen") String slug,
            @NotBlank @Size(max = 120) String titulo, @NotBlank @Size(max = 20000) String conteudo, Situacao situacao) {
    }

    public record PaginaResponse(Long id, Long lojaId, String slug, String titulo, String conteudo, Situacao situacao, Instant dataAtualizacao) {
    }

    public record MenuRequest(@NotNull Long lojaId, @NotNull PosicaoMenu posicao, @NotBlank @Size(max = 60) String rotulo,
            @NotBlank @Size(max = 300) @Pattern(regexp = "^(/|https?://).*", message = "use um caminho (/pagina/x) ou URL http(s)") String url,
            Situacao situacao) {
    }

    public record MenuResponse(Long id, Long lojaId, PosicaoMenu posicao, String rotulo, String url, int ordem, Situacao situacao) {
    }

    public record FreteRegraRequest(@NotNull Long lojaId, @NotBlank @Size(max = 80) String nome,
            @NotBlank @Pattern(regexp = "^\\d{8}$", message = "CEP com 8 dígitos") String cepInicio,
            @NotBlank @Pattern(regexp = "^\\d{8}$", message = "CEP com 8 dígitos") String cepFim,
            @DecimalMin("0.001") BigDecimal pesoMaxKg, @NotNull @DecimalMin("0") BigDecimal valorBase,
            @DecimalMin("0") BigDecimal valorPorKg, @NotNull @Min(0) @Max(120) Integer prazoDias,
            @DecimalMin("0.01") BigDecimal gratisAcima, Situacao situacao) {
    }

    public record FreteRegraResponse(Long id, Long lojaId, String nome, String cepInicio, String cepFim, BigDecimal pesoMaxKg,
            BigDecimal valorBase, BigDecimal valorPorKg, int prazoDias, BigDecimal gratisAcima, Situacao situacao) {
    }

    public record UsuarioRequest(@NotNull Long lojaId, @NotBlank @Size(max = 120) String nome,
            @NotBlank @Email @Size(max = 120) String email, @NotNull PapelUsuarioLoja papel, Situacao situacao) {
    }

    public record UsuarioResponse(Long id, Long lojaId, String nome, String email, PapelUsuarioLoja papel, Situacao situacao) {
    }

    public record PapelResponse(PapelUsuarioLoja papel, String descricao) {
    }

    public record ClienteResumo(Long id, String nome, String email, String telefone, long pedidos, BigDecimal totalGasto, Instant ultimaCompra, Instant dataCriacao) {
    }

    public record CarrinhoAbandonadoResumo(Long id, String email, int itens, BigDecimal valor, boolean lembreteEnviado, Instant dataAtualizacao,
            String situacaoLembrete) {
    }

    public record EstoqueLinha(Long varianteId, Long produtoId, String produto, String sku, BigDecimal quantidade, BigDecimal reservado,
            BigDecimal disponivel, Situacao situacao) {
    }

    public record AjusteEstoque(@NotNull @DecimalMin("0") BigDecimal quantidade) {
    }

    public record VitrineInstitucional(String seoTitulo, String seoDescricao, String seoPalavras, boolean indexavel,
            String googleAnalyticsId, String metaPixelId, boolean retiradaAtiva, String retiradaEndereco, Integer retiradaPrazoHoras,
            String retiradaInstrucoes, boolean pixAtivo, boolean cartaoAtivo, boolean boletoAtivo, java.util.List<MenuResponse> menus, java.util.List<PaginaResumo> paginas) {
    }

    public record PaginaResumo(String slug, String titulo) {
    }
}
