package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.domain.Situacao;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.dto.CupomRequest;
import br.com.cactusdigital.erp.loja.dto.CupomResponse;
import br.com.cactusdigital.erp.loja.entity.CupomLoja;
import br.com.cactusdigital.erp.loja.entity.TipoCupom;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.CupomLojaRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro de cupons (staff) e resgate no checkout (comprador, via {@code CarrinhoService}). */
@Service
@RequiredArgsConstructor
public class CupomService {

    private final CupomLojaRepository repository;
    private final br.com.cactusdigital.erp.loja.config.EscopoLoja escopo;

    @Transactional(readOnly = true)
    public Page<CupomResponse> listar(Long lojaId, Pageable pageable) {
        lojaId = escopo.resolver(lojaId);
        Page<CupomLoja> pagina = lojaId != null ? repository.findByLojaId(lojaId, pageable) : repository.findAll(pageable);
        return pagina.map(this::paraResposta);
    }

    @Transactional
    public CupomResponse criar(CupomRequest request) {
        escopo.exigir(request.lojaId());
        String codigo = request.codigo().toUpperCase(Locale.ROOT);
        if (repository.existsByLojaIdAndCodigo(request.lojaId(), codigo)) {
            throw new ConflictException(LojaVirtualErrorCode.CUPOM_CODIGO_JA_UTILIZADO);
        }
        if (request.tipo() == TipoCupom.PERCENTUAL && request.valor().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessException(LojaVirtualErrorCode.CUPOM_PERCENTUAL_INVALIDO);
        }
        return paraResposta(repository.save(CupomLoja.builder()
                .lojaId(request.lojaId()).codigo(codigo).tipo(request.tipo()).valor(request.valor())
                .valorMinimo(request.valorMinimo()).validoAte(request.validoAte()).usosMaximos(request.usosMaximos())
                .build()));
    }

    @Transactional
    public CupomResponse alterarSituacao(Long id, Situacao situacao) {
        CupomLoja cupom = repository.findById(id).orElseThrow(() -> NotFoundException.of("Cupom", id));
        escopo.exigir(cupom.getLojaId());
        cupom.setSituacao(situacao);
        return paraResposta(cupom);
    }

    /**
     * Valida o cupom para o subtotal e consome um uso, tudo com o cupom travado. Qualquer regra violada (inexistente,
     * inativo, vencido, esgotado, abaixo do mínimo) → 422 e nada é consumido. Roda dentro da transação do checkout:
     * se o pedido não for criado, o uso também volta.
     */
    @Transactional
    public Resgate resgatar(Long lojaId, String codigoInformado, BigDecimal subtotal) {
        String codigo = codigoInformado.trim().toUpperCase(Locale.ROOT);
        CupomLoja cupom = repository.buscarParaAtualizar(lojaId, codigo)
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.CUPOM_INVALIDO));
        boolean vencido = cupom.getValidoAte() != null && cupom.getValidoAte().isBefore(LocalDate.now());
        boolean esgotado = cupom.getUsosMaximos() != null && cupom.getUsosRealizados() >= cupom.getUsosMaximos();
        boolean abaixoDoMinimo = cupom.getValorMinimo() != null && subtotal.compareTo(cupom.getValorMinimo()) < 0;
        if (cupom.getSituacao() != Situacao.ATIVO || vencido || esgotado || abaixoDoMinimo) {
            throw new BusinessException(LojaVirtualErrorCode.CUPOM_INVALIDO);
        }
        cupom.setUsosRealizados(cupom.getUsosRealizados() + 1);
        return new Resgate(cupom.getCodigo(), cupom.calcularDesconto(subtotal));
    }

    /** Devolve o uso consumido por um pedido que não vai se concretizar (cancelado/expirado). Nunca fica negativo. */
    @Transactional
    public void devolverUso(Long lojaId, String codigo) {
        repository.buscarParaAtualizar(lojaId, codigo).ifPresent(c -> c.setUsosRealizados(Math.max(0, c.getUsosRealizados() - 1)));
    }

    public record Resgate(String codigo, BigDecimal desconto) {
    }

    private CupomResponse paraResposta(CupomLoja c) {
        return new CupomResponse(c.getId(), c.getLojaId(), c.getCodigo(), c.getTipo(), c.getValor(), c.getValorMinimo(),
                c.getValidoAte(), c.getUsosMaximos(), c.getUsosRealizados(), c.getSituacao());
    }
}
