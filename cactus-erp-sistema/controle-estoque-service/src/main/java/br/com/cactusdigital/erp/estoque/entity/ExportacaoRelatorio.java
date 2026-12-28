package br.com.cactusdigital.erp.estoque.entity;

import br.com.cactusdigital.erp.common.domain.BaseEntity;
import br.com.cactusdigital.erp.common.report.ReportFormat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.Length;

/** Arquivo da central de relatórios gerado em segundo plano; com {@code frequencia}, é regerado periodicamente. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "exportacao_relatorio")
public class ExportacaoRelatorio extends BaseEntity {

    public enum Situacao { PENDENTE, CONCLUIDO, ERRO }

    public enum Frequencia { DIARIA, SEMANAL, MENSAL }

    @Column(name = "empresa_id", nullable = false, updatable = false)
    private Long empresaId;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private Long usuarioId;

    @Column(name = "modelo", nullable = false, length = 40)
    private String modelo;

    @Enumerated(EnumType.STRING)
    @Column(name = "formato", nullable = false, length = 10, columnDefinition = "varchar(10)")
    private ReportFormat formato;

    @Column(name = "pedido", nullable = false, length = 4000)
    private String pedido;

    @Column(name = "com_custo", nullable = false)
    private boolean comCusto;

    @Enumerated(EnumType.STRING)
    @Column(name = "frequencia", length = 10, columnDefinition = "varchar(10)")
    private Frequencia frequencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 10, columnDefinition = "varchar(10)")
    private Situacao situacao = Situacao.PENDENTE;

    @Column(name = "proxima_execucao")
    private Instant proximaExecucao;

    @Column(name = "gerado_em")
    private Instant geradoEm;

    @Column(name = "erro", length = 500)
    private String erro;

    @Column(name = "conteudo", length = Length.LONG32)
    private byte[] conteudo;
}
