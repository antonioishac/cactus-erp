package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.ConfigPagamentoRequest;
import br.com.cactusdigital.erp.loja.dto.ConfigPagamentoResponse;
import br.com.cactusdigital.erp.loja.entity.LojaConfigPagamento;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.repository.LojaConfigPagamentoRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Regras de pagamento por loja (parcelamento, validade do PIX/boleto, limites do antifraude). Sem linha vale o padrão. */
@Service
@RequiredArgsConstructor
public class ConfigPagamentoService {

    private final LojaConfigPagamentoRepository repository;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;

    /** Configuração efetiva da loja (a gravada ou o padrão, não persistido). */
    @Transactional(readOnly = true)
    public LojaConfigPagamento da(Long lojaId) {
        return repository.findByLojaId(lojaId).orElseGet(() -> LojaConfigPagamento.builder().lojaId(lojaId).build());
    }

    @Transactional(readOnly = true)
    public ConfigPagamentoResponse consultar(Long lojaId) {
        escopo.exigir(lojaId);
        exigirLoja(lojaId);
        return paraResposta(da(lojaId));
    }

    @Transactional
    public ConfigPagamentoResponse salvar(Long lojaId, ConfigPagamentoRequest r) {
        escopo.exigir(lojaId);
        exigirLoja(lojaId);
        if (r.parcelasSemJuros() > r.parcelasMax()) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CONFIG_INVALIDA,
                    "As parcelas sem juros não podem passar do máximo de parcelas");
        }
        if (!(r.pixAtivo() == null || r.pixAtivo()) && !(r.cartaoAtivo() == null || r.cartaoAtivo()) && !(r.boletoAtivo() == null || r.boletoAtivo())) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CONFIG_INVALIDA, "Mantenha ao menos uma forma de pagamento ligada");
        }
        if (r.antifraudeValorAnalise().compareTo(r.antifraudeValorRecusa()) > 0) {
            throw new BusinessException(LojaVirtualErrorCode.PAGAMENTO_CONFIG_INVALIDA,
                    "O limite de análise não pode ser maior que o de recusa");
        }
        LojaConfigPagamento c = repository.findByLojaId(lojaId)
                .orElseGet(() -> LojaConfigPagamento.builder().lojaId(lojaId).build());
        c.setParcelasMax(r.parcelasMax());
        c.setParcelasSemJuros(r.parcelasSemJuros());
        c.setJurosMensalPercent(r.jurosMensalPercent());
        c.setParcelaMinima(r.parcelaMinima());
        c.setPixExpiracaoMinutos(r.pixExpiracaoMinutos());
        c.setBoletoVencimentoDias(r.boletoVencimentoDias());
        c.setPixAtivo(r.pixAtivo() == null || r.pixAtivo());
        c.setCartaoAtivo(r.cartaoAtivo() == null || r.cartaoAtivo());
        c.setBoletoAtivo(r.boletoAtivo() == null || r.boletoAtivo());
        if (r.naEntregaAtivo() != null) {
            c.setNaEntregaAtivo(r.naEntregaAtivo());
        }
        c.setAntifraudeValorAnalise(r.antifraudeValorAnalise());
        c.setAntifraudeValorRecusa(r.antifraudeValorRecusa());
        return paraResposta(repository.save(c));
    }

    private void exigirLoja(Long lojaId) {
        if (!lojaRepository.existsById(lojaId)) {
            throw NotFoundException.of("Loja", lojaId);
        }
    }

    private ConfigPagamentoResponse paraResposta(LojaConfigPagamento c) {
        return new ConfigPagamentoResponse(c.getLojaId(), c.getParcelasMax(), c.getParcelasSemJuros(), c.getJurosMensalPercent(),
                c.getParcelaMinima(), c.getPixExpiracaoMinutos(), c.getBoletoVencimentoDias(), c.getAntifraudeValorAnalise(),
                c.getAntifraudeValorRecusa(), c.isPixAtivo(), c.isCartaoAtivo(), c.isBoletoAtivo(), c.isNaEntregaAtivo());
    }
}
