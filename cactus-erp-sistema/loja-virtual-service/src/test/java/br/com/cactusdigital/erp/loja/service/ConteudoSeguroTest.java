package br.com.cactusdigital.erp.loja.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import org.junit.jupiter.api.Test;

class ConteudoSeguroTest {

    @Test
    void removeComentarioEAceitaUrlHttpsEInterna() {
        assertThat(ConteudoSeguro.css(".a{color:red} /* x */")).isEqualTo(".a{color:red}");
        assertThat(ConteudoSeguro.css(".a{background:url('https://cdn.x.com/a.png')}")).contains("https://cdn.x.com");
        assertThat(ConteudoSeguro.css(".a{background:url(/img/a.png)}")).isNotNull();
        assertThat(ConteudoSeguro.css("  ")).isNull();
    }

    @Test
    void recusaVetoresDeInjecao() {
        for (String ruim : new String[] {"@IMPORT 'x';", "a{b:url(//evil.com/x)}", "a{b:url(javascript:alert(1))}", "a{width:EXPRESSION(1)}",
                "a{b:\\75rl(x)}", "</style><script>", "a{-moz-binding:url(x)}"}) {
            assertThatThrownBy(() -> ConteudoSeguro.css(ruim)).as(ruim).isInstanceOf(BusinessException.class);
        }
    }
}
