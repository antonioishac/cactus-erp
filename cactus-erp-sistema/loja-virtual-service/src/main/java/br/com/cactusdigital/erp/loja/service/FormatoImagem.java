package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;

/** Tipo de imagem aceito, reconhecido pela assinatura do arquivo — nunca pelo que o cliente declarou. */
record FormatoImagem(String contentType, String extensao) {

    static FormatoImagem detectar(byte[] b) {
        if (comeca(b, 0, 0xFF, 0xD8, 0xFF)) {
            return new FormatoImagem("image/jpeg", ".jpg");
        }
        if (comeca(b, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
            return new FormatoImagem("image/png", ".png");
        }
        if (comeca(b, 0, 'R', 'I', 'F', 'F') && comeca(b, 8, 'W', 'E', 'B', 'P')) {
            return new FormatoImagem("image/webp", ".webp");
        }
        throw new BusinessException(LojaVirtualErrorCode.IMAGEM_FORMATO_INVALIDO);
    }

    /** Para chaves geradas por nós, onde a extensão é confiável. */
    static String contentTypeDaChave(String chave) {
        return chave.endsWith(".png") ? "image/png" : chave.endsWith(".webp") ? "image/webp" : "image/jpeg";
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
