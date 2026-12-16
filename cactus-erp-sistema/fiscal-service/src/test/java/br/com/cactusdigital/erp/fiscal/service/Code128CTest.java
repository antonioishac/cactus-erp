package br.com.cactusdigital.erp.fiscal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class Code128CTest {

    // Valor de referência gerado pela biblioteca python-barcode (Code 128, subconjunto C) para a mesma chave.
    private static final String CHAVE = "35261212345678000195550010000000011000000019";
    private static final String ESPERADO = "1101001110010001000110111001001101011001110010110011100100010110001110001011011000010100110110011001100110110010111101000111010001101101100110011001000100110110011001101100110011011001100110011011001100100010011011001100110110011001101100110011001011100110001101101100011101011";

    @Test
    void chaveDe44DigitosGeraOsMesmosModulosDaReferencia() {
        assertThat(Code128C.modulos(CHAVE)).isEqualTo(ESPERADO).hasSize(277);
    }

    @Test
    void imagemTemZonaDeSilencioELarguraDosModulos() {
        var img = Code128C.imagem(CHAVE, 3, 40);
        assertThat(img.getWidth()).isEqualTo((277 + 20) * 3);
        assertThat(img.getHeight()).isEqualTo(40);
        assertThat(img.getRGB(0, 0)).isEqualTo(0xFFFFFFFF); // silêncio à esquerda
        assertThat(img.getRGB(10 * 3, 0)).isEqualTo(0xFF000000); // primeira barra do start
    }

    @Test
    void recusaEntradaImpar() {
        assertThatThrownBy(() -> Code128C.modulos("123")).isInstanceOf(IllegalArgumentException.class);
    }
}
