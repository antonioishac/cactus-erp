package br.com.cactuserp.pdv.config.util;

import br.com.cactuserp.pdv.service.EstadoSincronizacao;
import br.com.cactuserp.pdv.service.dto.SituacaoSincronizacao;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.util.Duration;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Liga um {@link Label} ao estado da sincronização com o ERP: cinza (desligada), verde (ok),
 * vermelho (erro) ou azul (sincronizando). Atualiza a cada 5 s lendo só memória. As cores
 * ficam em {@code pdv-controles.css} (classes {@code sync-*}).
 */
@Component
public class IndicadorSincronizacao {

    private final EstadoSincronizacao estado;

    public IndicadorSincronizacao(EstadoSincronizacao estado) {
        this.estado = estado;
    }

    /** @param aoClicar ação ao clicar (pode ser null: só exibe) */
    public void vincular(Label rotulo, Runnable aoClicar) {
        var css = IndicadorSincronizacao.class.getResource("/fxml/styles/pdv-controles.css");
        if (css != null && !rotulo.getStylesheets().contains(css.toExternalForm())) {
            rotulo.getStylesheets().add(css.toExternalForm());
        }
        rotulo.getStyleClass().add("sync-indicador");
        if (aoClicar != null) {
            rotulo.setCursor(Cursor.HAND);
            rotulo.setOnMouseClicked(e -> aoClicar.run());
        }
        atualizar(rotulo);
        Timeline linha = new Timeline(new KeyFrame(Duration.seconds(5), e -> atualizar(rotulo)));
        linha.setCycleCount(Animation.INDEFINITE);
        linha.play();
    }

    private void atualizar(Label rotulo) {
        SituacaoSincronizacao s = estado.situacao(Instant.now());
        rotulo.getStyleClass().removeIf(c -> c.startsWith("sync-estado-"));
        rotulo.getStyleClass().add("sync-estado-" + s.estado().name().toLowerCase());
        rotulo.setText("●  " + s.texto());
    }
}
