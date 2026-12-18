package br.com.cactusdigital.erp.cadastro.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class EmpresaIdentidadeServiceTest {

    @Test
    void reconheceTipoPeloConteudoEIgnoraExtensao() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0};
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0};
        byte[] html = "<html><script>alert(1)</script>".getBytes();
        assertThat(EmpresaIdentidadeService.tipoPeloConteudo(png)).isEqualTo("image/png");
        assertThat(EmpresaIdentidadeService.tipoPeloConteudo(jpeg)).isEqualTo("image/jpeg");
        assertThat(EmpresaIdentidadeService.tipoPeloConteudo(html)).isNull();
    }
}
