package br.com.cactusdigital.erp.agentes.llm;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Decorador que informa os tokens de cada chamada (consumo da credencial própria da empresa). Falha ao contar não derruba a chamada. */
public class ModeloContabilizado implements ModeloLinguagem {

    private static final Logger log = LoggerFactory.getLogger(ModeloContabilizado.class);

    private final ModeloLinguagem delegado;
    private final BiConsumer<Long, Long> contador;

    public ModeloContabilizado(ModeloLinguagem delegado, BiConsumer<Long, Long> contador) {
        this.delegado = delegado;
        this.contador = contador;
    }

    @Override
    public PerfilModelo perfil() {
        return delegado.perfil();
    }

    @Override
    public RespostaModelo responder(String sistema, String usuario) {
        return contar(delegado.responder(sistema, usuario));
    }

    @Override
    public RespostaModelo conversarComFerramentas(String sistema, String usuario, Object ferramentas) {
        return contar(delegado.conversarComFerramentas(sistema, usuario, ferramentas));
    }

    @Override
    public RespostaModelo responderComImagem(String sistema, String usuario, byte[] imagem, String contentType) {
        return contar(delegado.responderComImagem(sistema, usuario, imagem, contentType));
    }

    private RespostaModelo contar(RespostaModelo resposta) {
        try {
            contador.accept(resposta.tokensEntrada(), resposta.tokensSaida());
        } catch (RuntimeException e) {
            log.warn("Não foi possível contabilizar o consumo da credencial: {}", e.getClass().getSimpleName());
        }
        return resposta;
    }
}
