package br.com.cactusdigital.erp.loja.dto;

import br.com.cactusdigital.erp.loja.entity.Densidade;
import br.com.cactusdigital.erp.loja.entity.EstiloBotao;
import br.com.cactusdigital.erp.loja.entity.EstiloCard;
import br.com.cactusdigital.erp.loja.entity.ModoTema;
import br.com.cactusdigital.erp.loja.entity.SecaoHome;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Tema completo da vitrine (PUT substitui tudo). Campo nulo volta ao padrão / limpa o valor. */
public record TemaRequest(
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corPrimaria,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corSecundaria,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corDestaque,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corFundo,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corTexto,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corFundoEscuro,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "use #rrggbb") String corTextoEscuro,
        @Size(max = 40) String fonte,
        @Min(0) @Max(32) Integer raioBorda,
        EstiloBotao estiloBotao,
        EstiloCard estiloCard,
        Densidade densidade,
        ModoTema modoTema,
        @Min(2) @Max(6) Integer colunasGrade,
        @Valid @Size(max = 7) List<SecaoHomeDto> homeSecoes,
        @Size(max = 5000) String cssCustomizado,
        @Size(max = 3) String moeda,
        @Size(max = 5) String idioma,
        @Size(max = 160) String textoParcelamento,
        @Size(max = 160) String avisoTopo,
        @Pattern(regexp = "^$|^(/|https?://)\\S*$", message = "use caminho interno ou URL http(s)") @Size(max = 300) String avisoLink) {

    public record SecaoHomeDto(SecaoHome secao, boolean ativa) {
    }
}
