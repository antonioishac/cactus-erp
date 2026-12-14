package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.ImagemProdutoResponse;
import br.com.cactusdigital.erp.loja.entity.ImagemProdutoLoja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.ImagemProdutoLojaRepository;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

/** Imagens do produto. O tipo vem do conteúdo do arquivo (assinatura), nunca do que o cliente declarou. */
@Service
@RequiredArgsConstructor
public class ImagemProdutoService {

    static final long TAMANHO_MAXIMO = 5L * 1024 * 1024;
    static final int MAXIMO_POR_PRODUTO = 8;

    public record Conteudo(Resource arquivo, String contentType) {
    }

    private record Formato(String contentType, String extensao) {
    }

    private final ImagemProdutoLojaRepository repository;
    private final ProdutoLojaService produtoService;
    private final ImagemStorageService storage;

    @Transactional(readOnly = true)
    public List<ImagemProdutoResponse> listar(Long produtoId) {
        produtoService.buscarEntidade(produtoId);
        return repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId).stream().map(this::paraResposta).toList();
    }

    @Transactional
    public ImagemProdutoResponse adicionar(Long produtoId, MultipartFile arquivo) {
        produtoService.buscarEntidade(produtoId);
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_GRANDE);
        }
        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException e) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_ARMAZENAMENTO);
        }
        Formato formato = detectar(bytes);
        bytes = ProcessadorImagem.processar(bytes, formato.contentType());
        List<ImagemProdutoLoja> atuais = repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId);
        if (atuais.size() >= MAXIMO_POR_PRODUTO) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_LIMITE);
        }
        String chave = UUID.randomUUID() + formato.extensao();
        storage.gravar(chave, bytes);
        aposTransacao(false, chave);
        return paraResposta(repository.save(ImagemProdutoLoja.builder()
                .produtoLojaId(produtoId)
                .chave(chave)
                .contentType(formato.contentType())
                .ordem(atuais.isEmpty() ? 0 : atuais.getLast().getOrdem() + 1)
                .build()));
    }

    @Transactional
    public void tornarPrincipal(Long produtoId, Long imagemId) {
        produtoService.buscarEntidade(produtoId);
        ImagemProdutoLoja escolhida = buscar(produtoId, imagemId);
        int ordem = 1;
        for (ImagemProdutoLoja imagem : repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId)) {
            imagem.setOrdem(imagem.getId().equals(escolhida.getId()) ? 0 : ordem++);
        }
    }

    @Transactional
    public void remover(Long produtoId, Long imagemId) {
        produtoService.buscarEntidade(produtoId);
        ImagemProdutoLoja imagem = buscar(produtoId, imagemId);
        repository.delete(imagem);
        aposTransacao(true, imagem.getChave());
    }

    @Transactional(readOnly = true)
    public Conteudo conteudo(Long produtoId, Long imagemId) {
        produtoService.buscarEntidade(produtoId);
        return conteudoDe(buscar(produtoId, imagemId));
    }

    Conteudo conteudoDe(ImagemProdutoLoja imagem) {
        Resource arquivo = storage.ler(imagem.getChave());
        if (!arquivo.exists()) {
            throw NotFoundException.of("Arquivo da imagem", imagem.getId());
        }
        return new Conteudo(arquivo, imagem.getContentType());
    }

    private ImagemProdutoLoja buscar(Long produtoId, Long imagemId) {
        return repository.findByIdAndProdutoLojaId(imagemId, produtoId)
                .orElseThrow(() -> NotFoundException.of("Imagem do produto", imagemId));
    }

    /** Só mexe no disco quando o banco confirma: apaga após commit, ou desfaz a gravação após rollback. */
    private void aposTransacao(boolean apagarNoCommit, String chave) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if ((status == STATUS_COMMITTED) == apagarNoCommit) {
                    storage.remover(chave);
                }
            }
        });
    }

    private static Formato detectar(byte[] b) {
        if (comeca(b, 0, 0xFF, 0xD8, 0xFF)) {
            return new Formato("image/jpeg", ".jpg");
        }
        if (comeca(b, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return new Formato("image/png", ".png");
        }
        if (comeca(b, 0, 'R', 'I', 'F', 'F') && comeca(b, 8, 'W', 'E', 'B', 'P')) {
            return new Formato("image/webp", ".webp");
        }
        throw new BusinessException(LojaVirtualErrorCode.IMAGEM_FORMATO_INVALIDO);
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

    private ImagemProdutoResponse paraResposta(ImagemProdutoLoja imagem) {
        return new ImagemProdutoResponse(imagem.getId(), imagem.getContentType());
    }
}
