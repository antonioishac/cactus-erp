package br.com.cactusdigital.erp.mobile.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "tarefa_foto")
public class TarefaFoto {

    @Id
    @Column(name = "tarefa_id")
    private Long tarefaId;

    @Column(nullable = false, columnDefinition = "mediumblob")
    private byte[] conteudo;
}
