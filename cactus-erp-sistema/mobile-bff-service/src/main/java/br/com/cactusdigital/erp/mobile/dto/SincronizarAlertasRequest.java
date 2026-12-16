package br.com.cactusdigital.erp.mobile.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * O que o celular/ERP está vendo agora. {@code tiposAvaliados} são os tipos que o usuário tem permissão de ver
 * e consultou com sucesso: só alertas desses tipos podem ser dados como resolvidos por esta chamada.
 */
public record SincronizarAlertasRequest(
        @NotNull @Size(max = 40) List<@NotEmpty @Size(max = 60) String> tiposAvaliados,
        @NotNull @Size(max = 500) List<@Valid ItemAlerta> itens) {

    public record ItemAlerta(
            @NotEmpty @Size(max = 60) String tipo,
            @NotEmpty @Size(max = 120) String chave,
            @NotEmpty @Size(max = 200) String titulo,
            @Size(max = 500) String detalhe,
            boolean grave) {}
}
