package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Arquivos de imagem em disco local. As chaves são geradas pelo servidor (UUID), nunca vêm do cliente. */
@Slf4j
@Service
public class ImagemStorageService {

    private final Path base;

    public ImagemStorageService(@Value("${cactus.loja.imagens.base-path}") String caminho) {
        this.base = Path.of(caminho).toAbsolutePath().normalize();
    }

    public void gravar(String chave, byte[] conteudo) {
        try {
            Files.createDirectories(base);
            Files.write(base.resolve(chave), conteudo);
        } catch (IOException e) {
            log.error("Falha ao gravar imagem {} em {}", chave, base, e);
            throw new BusinessException(LojaVirtualErrorCode.IMAGEM_ARMAZENAMENTO);
        }
    }

    /** Para arquivo recém-gravado: some se a transação não confirmar. */
    public void apagarSeDesfizer(String chave) {
        aposTransacao(false, chave);
    }

    /** Para arquivo substituído ou excluído: só sai do disco depois do commit. */
    public void apagarAoConfirmar(String chave) {
        aposTransacao(true, chave);
    }

    private void aposTransacao(boolean apagarNoCommit, String chave) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if ((status == STATUS_COMMITTED) == apagarNoCommit) {
                    remover(chave);
                }
            }
        });
    }

    public Resource ler(String chave) {
        return new FileSystemResource(base.resolve(chave));
    }

    /** Falha ao apagar só deixa um arquivo órfão: registra e segue. */
    public void remover(String chave) {
        try {
            Files.deleteIfExists(base.resolve(chave));
        } catch (IOException e) {
            log.warn("Não foi possível apagar a imagem {}", chave, e);
        }
    }
}
