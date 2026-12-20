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
import org.springframework.web.multipart.MultipartFile;

/** Imagens do produto. O tipo vem do conteúdo do arquivo (assinatura), nunca do que o cliente declarou. */
@Service
@RequiredArgsConstructor
public class ImagemProdutoService {

    static final long TAMANHO_MAXIMO = 5L * 1024 * 1024;
    static final int MAXIMO_POR_PRODUTO = 8;

    public record Conteudo(Resource arquivo, String contentType) {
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
        FormatoImagem formato = FormatoImagem.detectar(bytes);
        bytes = ProcessadorImagem.processar(bytes, formato.contentType());
        List<ImagemProdutoLoja> atuais = repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId);
        if (atuais.size() >= MAXIMO_POR_PRODUTO) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_LIMITE);
        }
        String chave = UUID.randomUUID() + formato.extensao();
        storage.gravar(chave, bytes);
        storage.apagarSeDesfizer(chave);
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

    /** Nova ordem das imagens; a primeira vira a principal. A lista deve ter exatamente as imagens do produto. */
    @Transactional
    public void reordenar(Long produtoId, List<Long> ids) {
        produtoService.buscarEntidade(produtoId);
        java.util.Map<Long, ImagemProdutoLoja> atuais = new java.util.HashMap<>();
        repository.findByProdutoLojaIdOrderByOrdemAscIdAsc(produtoId).forEach(i -> atuais.put(i.getId(), i));
        if (ids.size() != atuais.size() || new java.util.HashSet<>(ids).size() != ids.size() || !atuais.keySet().containsAll(ids)) {
            throw new BusinessException(LojaVirtualErrorCode.ORDEM_INVALIDA);
        }
        for (int i = 0; i < ids.size(); i++) {
            atuais.get(ids.get(i)).setOrdem(i);
        }
    }

    @Transactional
    public void remover(Long produtoId, Long imagemId) {
        produtoService.buscarEntidade(produtoId);
        ImagemProdutoLoja imagem = buscar(produtoId, imagemId);
        repository.delete(imagem);
        storage.apagarAoConfirmar(imagem.getChave());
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

    private ImagemProdutoResponse paraResposta(ImagemProdutoLoja imagem) {
        return new ImagemProdutoResponse(imagem.getId(), imagem.getContentType());
    }
}
