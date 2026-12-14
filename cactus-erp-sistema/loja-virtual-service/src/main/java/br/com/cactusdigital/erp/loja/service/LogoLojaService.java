package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Logo da loja. Mesmas regras das imagens de produto, com limite menor. */
@Service
@RequiredArgsConstructor
public class LogoLojaService {

    static final long TAMANHO_MAXIMO = 1024L * 1024;

    private final LojaService lojaService;
    private final ImagemStorageService storage;

    @Transactional
    public void definir(Long lojaId, MultipartFile arquivo) {
        Loja loja = lojaService.buscarEntidade(lojaId);
        if (arquivo.getSize() > TAMANHO_MAXIMO) {
            throw new BusinessException(LojaVirtualErrorCode.LOGO_GRANDE);
        }
        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException e) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_ARMAZENAMENTO);
        }
        FormatoImagem formato = FormatoImagem.detectar(bytes);
        String chave = "logo-" + UUID.randomUUID() + formato.extensao();
        storage.gravar(chave, ProcessadorImagem.processar(bytes, formato.contentType()));
        storage.apagarSeDesfizer(chave);
        substituir(loja, chave);
    }

    @Transactional
    public void remover(Long lojaId) {
        substituir(lojaService.buscarEntidade(lojaId), null);
    }

    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo conteudo(Long lojaId) {
        return conteudoDe(lojaService.buscarEntidade(lojaId));
    }

    ImagemProdutoService.Conteudo conteudoDe(Loja loja) {
        if (loja.getLogoChave() == null || !storage.ler(loja.getLogoChave()).exists()) {
            throw NotFoundException.of("Logo da loja", loja.getId());
        }
        return new ImagemProdutoService.Conteudo(
                storage.ler(loja.getLogoChave()), FormatoImagem.contentTypeDaChave(loja.getLogoChave()));
    }

    private void substituir(Loja loja, String chave) {
        if (loja.getLogoChave() != null) {
            storage.apagarAoConfirmar(loja.getLogoChave());
        }
        loja.setLogoChave(chave);
    }
}
