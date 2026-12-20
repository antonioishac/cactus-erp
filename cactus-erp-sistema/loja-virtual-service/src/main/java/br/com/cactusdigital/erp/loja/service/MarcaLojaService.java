package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.entity.Loja;
import br.com.cactusdigital.erp.loja.entity.TemaLoja;
import br.com.cactusdigital.erp.loja.entity.TipoMarca;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.TemaLojaRepository;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Logo escuro, favicon e imagem social da loja (o logo claro segue em {@link LogoLojaService}). */
@Service
@RequiredArgsConstructor
public class MarcaLojaService {

    private final TemaLojaRepository repository;
    private final LojaService lojaService;
    private final VitrineService vitrineService;
    private final ImagemStorageService storage;

    @Transactional
    public void definir(Long lojaId, TipoMarca tipo, MultipartFile arquivo) {
        lojaService.buscarEntidade(lojaId);
        if (arquivo.getSize() > tipo.tamanhoMaximo()) {
            throw new BusinessException(LojaVirtualErrorCode.MARCA_IMAGEM_GRANDE);
        }
        byte[] bytes;
        try {
            bytes = arquivo.getBytes();
        } catch (IOException e) {
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_ARMAZENAMENTO);
        }
        FormatoImagem formato = FormatoImagem.detectar(bytes);
        String chave = tipo.slug() + "-" + UUID.randomUUID() + formato.extensao();
        storage.gravar(chave, ProcessadorImagem.processar(bytes, formato.contentType()));
        storage.apagarSeDesfizer(chave);
        trocar(temaDe(lojaId), tipo, chave);
    }

    @Transactional
    public void remover(Long lojaId, TipoMarca tipo) {
        lojaService.buscarEntidade(lojaId);
        trocar(temaDe(lojaId), tipo, null);
    }

    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo conteudo(Long lojaId, TipoMarca tipo) {
        lojaService.buscarEntidade(lojaId);
        return conteudoDe(lojaId, tipo);
    }

    @Transactional(readOnly = true)
    public ImagemProdutoService.Conteudo daVitrine(String subdominio, TipoMarca tipo) {
        Loja loja = vitrineService.lojaAtiva(subdominio);
        return conteudoDe(loja.getId(), tipo);
    }

    private ImagemProdutoService.Conteudo conteudoDe(Long lojaId, TipoMarca tipo) {
        String chave = repository.findByLojaId(lojaId).map(t -> t.chaveDe(tipo)).orElse(null);
        if (chave == null || !storage.ler(chave).exists()) {
            throw NotFoundException.of("Imagem de marca", tipo.slug());
        }
        return new ImagemProdutoService.Conteudo(storage.ler(chave), FormatoImagem.contentTypeDaChave(chave));
    }

    private TemaLoja temaDe(Long lojaId) {
        return repository.findByLojaId(lojaId).orElseGet(() -> repository.save(TemaLoja.builder().lojaId(lojaId).build()));
    }

    private void trocar(TemaLoja tema, TipoMarca tipo, String chave) {
        String antiga = tema.chaveDe(tipo);
        if (antiga != null) {
            storage.apagarAoConfirmar(antiga);
        }
        tema.definirChave(tipo, chave);
    }
}
