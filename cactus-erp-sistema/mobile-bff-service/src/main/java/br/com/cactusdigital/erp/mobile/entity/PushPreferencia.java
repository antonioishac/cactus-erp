package br.com.cactusdigital.erp.mobile.entity;

import br.com.cactusdigital.erp.common.domain.FiltroEmpresa;
import org.hibernate.annotations.Filter;
import br.com.cactusdigital.erp.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
@Filter(name = FiltroEmpresa.NOME)
@Entity
@Table(name = "push_preferencia")
public class PushPreferencia extends BaseEntity {

    @Column(name = "empresa_id", nullable = false)
    private Long empresaId;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    /** Categorias desligadas, separadas por vírgula. */
    @lombok.Builder.Default
    @Column(nullable = false, length = 200)
    private String desligadas = "";

    @Column(name = "silencio_inicio")
    private LocalTime silencioInicio;

    @Column(name = "silencio_fim")
    private LocalTime silencioFim;

    @Column(name = "agrupar_minutos", nullable = false)
    private int agruparMinutos;

    @Column(name = "ultimo_aviso")
    private Instant ultimoAviso;

    @Column(name = "pendente_desde")
    private Instant pendenteDesde;

    @Column(name = "resumo_pendente", length = 300)
    private String resumoPendente;

    public Set<CategoriaAviso> categoriasDesligadas() {
        return Arrays.stream(desligadas.split(","))
                .filter(s -> !s.isBlank())
                .map(CategoriaAviso::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(CategoriaAviso.class)));
    }

    public boolean aceita(CategoriaAviso categoria) {
        return !categoriasDesligadas().contains(categoria);
    }

    /** Início incluído, fim excluído; o período pode atravessar a meia-noite. */
    public boolean emSilencio(LocalTime hora) {
        if (silencioInicio == null || silencioFim == null || silencioInicio.equals(silencioFim)) {
            return false;
        }
        boolean depoisDoInicio = !hora.isBefore(silencioInicio);
        boolean antesDoFim = hora.isBefore(silencioFim);
        return silencioInicio.isBefore(silencioFim) ? depoisDoInicio && antesDoFim : depoisDoInicio || antesDoFim;
    }

    /** Fora do silêncio e com o intervalo de agrupamento já cumprido. */
    public boolean podeEnviar(Instant agora, ZoneId fuso) {
        return !emSilencio(LocalTime.ofInstant(agora, fuso))
                && (agruparMinutos <= 0 || ultimoAviso == null
                        || !ultimoAviso.plus(Duration.ofMinutes(agruparMinutos)).isAfter(agora));
    }
}
