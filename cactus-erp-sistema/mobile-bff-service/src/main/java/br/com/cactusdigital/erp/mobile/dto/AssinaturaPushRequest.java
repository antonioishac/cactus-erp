package br.com.cactusdigital.erp.mobile.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Formato de {@code PushSubscription.toJSON()} do navegador. */
public record AssinaturaPushRequest(
        @NotBlank @Size(max = 1000) String endpoint,
        @NotNull @Valid Chaves keys) {

    public record Chaves(@NotBlank @Size(max = 200) String p256dh, @NotBlank @Size(max = 100) String auth) {}
}
