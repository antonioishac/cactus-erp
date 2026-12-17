package br.com.cactusdigital.erp.cadastro.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImagemProdutoArquivoServiceTest {

    @TempDir
    Path pasta;

    private ImagemProdutoArquivoService servico() {
        return new ImagemProdutoArquivoService(pasta.toString(), "http://erp.local:8081/");
    }

    private static byte[] png() throws Exception {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", saida);
        return saida.toByteArray();
    }

    @Test
    void gravaPngEDevolveUrlPublicaQueDepoisSeLe() throws Exception {
        ImagemProdutoArquivoService s = servico();
        String url = s.armazenar(png());
        assertThat(url).startsWith("http://erp.local:8081/api/v1/imagens-produto/").endsWith(".png");
        String chave = url.substring(url.lastIndexOf('/') + 1);
        assertThat(s.ler(chave)).isPresent();
        assertThat(ImagemProdutoArquivoService.contentTypeDaChave(chave)).isEqualTo("image/png");
    }

    @Test
    void recusaArquivoQueNaoEImagemMesmoComNomeDeImagem() {
        assertThatThrownBy(() -> servico().armazenar("<html>oi</html>".getBytes())).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> servico().armazenar(new byte[0])).isInstanceOf(BusinessException.class);
    }

    @Test
    void recusaAcimaDoLimiteDeTamanho() {
        byte[] grande = new byte[ImagemProdutoArquivoService.TAMANHO_MAXIMO + 1];
        grande[0] = (byte) 0xFF;
        assertThatThrownBy(() -> servico().armazenar(grande)).isInstanceOf(BusinessException.class);
    }

    @Test
    void leituraSoAceitaChavesGeradasPeloServico() {
        ImagemProdutoArquivoService s = servico();
        assertThat(s.ler("../application.yml")).isEmpty();
        assertThat(s.ler("..%2Fsegredo.png")).isEmpty();
        assertThat(s.ler("nao-existe.png")).isEmpty();
    }
}
