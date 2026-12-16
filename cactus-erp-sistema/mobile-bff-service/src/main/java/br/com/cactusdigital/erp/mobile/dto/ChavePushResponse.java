package br.com.cactusdigital.erp.mobile.dto;

/** {@code habilitado=false} quando o servidor ainda não tem as chaves VAPID configuradas. */
public record ChavePushResponse(boolean habilitado, String chavePublica) {}
