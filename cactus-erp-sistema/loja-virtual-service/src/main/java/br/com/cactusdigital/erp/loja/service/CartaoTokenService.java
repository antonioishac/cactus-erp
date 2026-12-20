package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.agendamento.TarefaUnica;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.loja.dto.CartaoTokenResponse;
import br.com.cactusdigital.erp.loja.dto.TokenizarCartaoRequest;
import br.com.cactusdigital.erp.loja.entity.CartaoToken;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.pagamento.cartao.CartaoUtil;
import br.com.cactusdigital.erp.loja.repository.CartaoTokenRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tokenização de cartão do provedor simulado: valida (Luhn, bandeira, validade, CVV), guarda só bandeira/BIN/final e
 * devolve um token de curta duração. O número completo e o CVV são descartados — o servidor nunca os persiste nem loga.
 */
@Service
@RequiredArgsConstructor
public class CartaoTokenService {

    static final int VALIDADE_MINUTOS = 30;
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final CartaoTokenRepository repository;

    @Transactional
    public CartaoTokenResponse tokenizar(TokenizarCartaoRequest r) {
        String numero = CartaoUtil.apenasDigitos(r.numero());
        String bandeira = CartaoUtil.bandeira(numero);
        if (!CartaoUtil.luhnValido(numero)) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CARTAO_INVALIDO, "Número do cartão inválido");
        }
        if ("DESCONHECIDA".equals(bandeira)) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CARTAO_INVALIDO, "Bandeira do cartão não aceita");
        }
        int ano = r.validadeAno() < 100 ? 2000 + r.validadeAno() : r.validadeAno();
        if (!CartaoUtil.validadeValida(r.validadeMes(), ano, YearMonth.now())) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CARTAO_INVALIDO, "Cartão vencido ou validade inválida");
        }
        if (!CartaoUtil.cvvValido(r.cvv(), bandeira)) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CARTAO_INVALIDO, "Código de segurança (CVV) inválido");
        }
        byte[] bytes = new byte[18];
        ALEATORIO.nextBytes(bytes);
        CartaoToken token = repository.save(CartaoToken.builder()
                .token("tok_sim_" + HexFormat.of().formatHex(bytes))
                .bandeira(bandeira)
                .bin(numero.substring(0, 6))
                .finalCartao(numero.substring(numero.length() - 4))
                .validadeMes(r.validadeMes())
                .validadeAno(ano)
                .titular(r.titular().trim().toUpperCase())
                .expiraEm(Instant.now().plus(VALIDADE_MINUTOS, ChronoUnit.MINUTES))
                .build());
        return new CartaoTokenResponse(token.getToken(), token.getBandeira(), token.getFinalCartao(), token.getValidadeMes(),
                token.getValidadeAno(), token.getExpiraEm());
    }

    /** Token válido (existe e não expirou) ou erro 422. */
    @Transactional(readOnly = true)
    public CartaoToken exigirValido(String token) {
        return repository.findByToken(token == null ? "" : token)
                .filter(t -> t.getExpiraEm().isAfter(Instant.now()))
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CARTAO_TOKEN_INVALIDO));
    }

    @TarefaUnica("cartao-token-limpeza")
    @Scheduled(cron = "${cactus.loja.pagamento.token-limpeza-cron:0 15 * * * *}")
    @Transactional
    public void limparExpirados() {
        repository.apagarExpirados(Instant.now().minus(1, ChronoUnit.HOURS));
    }
}
