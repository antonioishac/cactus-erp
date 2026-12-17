package br.com.cactusdigital.erp.cadastro.service;

import br.com.cactusdigital.erp.cadastro.exception.CadastroErrorCode;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

/**
 * Fotos de produto enviadas pelo ERP, gravadas em disco com chave UUID gerada aqui (o nome do cliente nunca
 * entra no caminho). O tipo vem da assinatura do arquivo, não do que o navegador declarou.
 */
@Slf4j
@Service
public class ImagemProdutoArquivoService {

    static final int TAMANHO_MAXIMO = 5 * 1024 * 1024;
    private static final long PIXELS_MAXIMOS = 40_000_000L;
    private static final Pattern CHAVE = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)");

    private final Path base;
    private final String urlPublica;

    public ImagemProdutoArquivoService(
            @Value("${cactus.cadastro.imagens.base-path}") String caminho,
            @Value("${cactus.cadastro.imagens.url-publica}") String urlPublica) {
        this.base = Path.of(caminho).toAbsolutePath().normalize();
        this.urlPublica = urlPublica.endsWith("/") ? urlPublica.substring(0, urlPublica.length() - 1) : urlPublica;
    }

    /** Valida, grava e devolve a URL pública da imagem. */
    public String armazenar(byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new BusinessException(CadastroErrorCode.IMAGEM_FORMATO_INVALIDO);
        }
        if (conteudo.length > TAMANHO_MAXIMO) {
            throw new BusinessException(CadastroErrorCode.IMAGEM_GRANDE);
        }
        String extensao = extensao(conteudo);
        if (!".webp".equals(extensao)) {
            validarPixels(conteudo);
        }
        String chave = UUID.randomUUID() + extensao;
        try {
            Files.createDirectories(base);
            Files.write(base.resolve(chave), conteudo);
        } catch (IOException e) {
            log.error("Falha ao gravar imagem de produto {} em {}", chave, base, e);
            throw new BusinessException(CadastroErrorCode.IMAGEM_ARMAZENAMENTO);
        }
        return urlPublica + "/api/v1/imagens-produto/" + chave;
    }

    /** Só chaves no formato que nós geramos: qualquer outra coisa (inclusive "../") não chega ao disco. */
    public Optional<Resource> ler(String chave) {
        if (chave == null || !CHAVE.matcher(chave).matches()) {
            return Optional.empty();
        }
        Resource recurso = new FileSystemResource(base.resolve(chave));
        return recurso.exists() ? Optional.of(recurso) : Optional.empty();
    }

    public static String contentTypeDaChave(String chave) {
        return chave.endsWith(".png") ? "image/png" : chave.endsWith(".webp") ? "image/webp" : "image/jpeg";
    }

    private static String extensao(byte[] b) {
        if (comeca(b, 0, 0xFF, 0xD8, 0xFF)) {
            return ".jpg";
        }
        if (comeca(b, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return ".png";
        }
        if (comeca(b, 0, 'R', 'I', 'F', 'F') && comeca(b, 8, 'W', 'E', 'B', 'P')) {
            return ".webp";
        }
        throw new BusinessException(CadastroErrorCode.IMAGEM_FORMATO_INVALIDO);
    }

    /** Lê só o cabeçalho: um arquivo pequeno pode declarar uma imagem gigante. */
    private static void validarPixels(byte[] bytes) {
        try (ImageInputStream entrada = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> leitores = ImageIO.getImageReaders(entrada);
            if (!leitores.hasNext()) {
                throw new BusinessException(CadastroErrorCode.IMAGEM_FORMATO_INVALIDO);
            }
            ImageReader leitor = leitores.next();
            try {
                leitor.setInput(entrada);
                if ((long) leitor.getWidth(0) * leitor.getHeight(0) > PIXELS_MAXIMOS) {
                    throw new BusinessException(CadastroErrorCode.IMAGEM_GRANDE);
                }
            } finally {
                leitor.dispose();
            }
        } catch (IOException | IllegalArgumentException e) {
            throw new BusinessException(CadastroErrorCode.IMAGEM_FORMATO_INVALIDO);
        }
    }

    private static boolean comeca(byte[] b, int inicio, int... assinatura) {
        if (b.length < inicio + assinatura.length) {
            return false;
        }
        for (int i = 0; i < assinatura.length; i++) {
            if ((b[inicio + i] & 0xFF) != assinatura[i]) {
                return false;
            }
        }
        return true;
    }
}
