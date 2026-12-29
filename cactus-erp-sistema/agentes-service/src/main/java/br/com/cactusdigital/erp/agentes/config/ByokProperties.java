package br.com.cactusdigital.erp.agentes.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * {@code cactus.agentes.byok.*}: chave de IA em nuvem trazida pela empresa. Desligado por padrão. Ligado, a
 * {@code chave-mestra} (Base64 de 32 bytes, fora do banco) é obrigatória em prod; fora de prod, sem ela, usa-se uma
 * chave efêmera (as credenciais gravadas deixam de abrir ao reiniciar). {@code hosts-permitidos} (lista separada por
 * vírgula) é obrigatória em prod para o provedor OPENAI_COMPATIVEL.
 * {@code chave-mestra-anterior} só durante a rotação: o que ela abre é recifrado com a atual na subida do serviço.
 */
@ConfigurationProperties(prefix = "cactus.agentes.byok")
public record ByokProperties(
        @DefaultValue("false") boolean habilitado,
        @DefaultValue("") String chaveMestra,
        @DefaultValue("") String chaveMestraAnterior,
        @DefaultValue("") String hostsPermitidos) {

    /** Nunca imprime a chave mestra. */
    @Override
    public String toString() {
        return "ByokProperties[habilitado=" + habilitado + ", chaveMestra=" + (chaveMestra.isBlank() ? "<vazia>" : "<oculta>") + "]";
    }
}
