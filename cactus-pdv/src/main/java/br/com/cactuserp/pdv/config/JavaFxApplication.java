package br.com.cactuserp.pdv.config;

import br.com.cactuserp.pdv.PdvApplication;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

public class JavaFxApplication extends Application {

    private ConfigurableApplicationContext springContext;
    private StageManager stageManager;

    @Override
    public void init() {
        // Nenhuma exceção some em silêncio: vira incidente com protocolo (log + PDV_INCIDENTE) e o operador vê o código.
        Thread.setDefaultUncaughtExceptionHandler((thread, erro) -> {
            String protocolo = br.com.cactuserp.pdv.config.log.IncidenteService.registrarEstatico("SISTEMA",
                    "Erro não tratado na thread " + thread.getName() + ": " + erro, erro);
            if (Platform.isFxApplicationThread()) {
                mostrarProtocolo(protocolo);
            } else {
                Platform.runLater(() -> mostrarProtocolo(protocolo));
            }
        });
        springContext = SpringApplication.run(PdvApplication.class);
        stageManager = springContext.getBean(StageManager.class);
        MedicaoDesempenho.contextoPronto();
    }

    @Override
    public void start(Stage primaryStage) {
        br.com.cactuserp.pdv.config.util.PopupPadrao.instalar();
        stageManager.setPrimaryStage(primaryStage);
        stageManager.showLoginScene();
        MedicaoDesempenho.primeiraTelaVisivel();
        //stageManager.showPdv2Scene();
    }

    private static void mostrarProtocolo(String protocolo) {
        try {
            javafx.scene.control.Alert alerta = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.ERROR,
                    "Ocorreu um erro inesperado e já foi registrado.\n\nInforme ao suporte o código: " + protocolo);
            alerta.setHeaderText("Erro inesperado");
            alerta.show();
        } catch (RuntimeException ignorado) {
            // sem tela disponível: o incidente já está no log
        }
    }

    @Override
    public void stop() {
        springContext.close();
        Platform.exit();
    }
}