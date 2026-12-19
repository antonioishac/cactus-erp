package br.com.cactusdigital.erp.agentes.llm;

import br.com.cactusdigital.erp.agentes.entity.PerfilModelo;
import java.util.concurrent.atomic.AtomicLong;

/** Decorador que soma os tokens de uma execução (o custo por empresa sai daqui). */
public class ModeloMedido implements ModeloLinguagem {

    private final ModeloLinguagem delegado;
    private final AtomicLong entrada = new AtomicLong();
    private final AtomicLong saida = new AtomicLong();

    public ModeloMedido(ModeloLinguagem delegado) {
        this.delegado = delegado;
    }

    @Override
    public PerfilModelo perfil() {
        return delegado.perfil();
    }

    @Override
    public RespostaModelo responder(String sistema, String usuario) {
        return somar(delegado.responder(sistema, usuario));
    }

    @Override
    public RespostaModelo conversarComFerramentas(String sistema, String usuario, Object ferramentas) {
        return somar(delegado.conversarComFerramentas(sistema, usuario, ferramentas));
    }

    @Override
    public RespostaModelo responderComImagem(String sistema, String usuario, byte[] imagem, String contentType) {
        return somar(delegado.responderComImagem(sistema, usuario, imagem, contentType));
    }

    private RespostaModelo somar(RespostaModelo resposta) {
        entrada.addAndGet(resposta.tokensEntrada());
        saida.addAndGet(resposta.tokensSaida());
        return resposta;
    }

    public long tokensEntrada() {
        return entrada.get();
    }

    public long tokensSaida() {
        return saida.get();
    }
}
