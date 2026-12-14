package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.entity.Carrinho;
import br.com.cactusdigital.erp.loja.entity.ItemCarrinho;
import br.com.cactusdigital.erp.loja.exception.LojaVirtualErrorCode;
import br.com.cactusdigital.erp.loja.frete.ProvedorFrete;
import br.com.cactusdigital.erp.loja.frete.ProvedorFrete.OpcaoFrete;
import br.com.cactusdigital.erp.loja.repository.CarrinhoRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cotação e validação de frete. O valor do frete do pedido é SEMPRE recalculado aqui no servidor a partir do CEP e
 * do peso do carrinho — o cliente só escolhe o código do serviço, nunca informa preço.
 */
@Service
public class FreteService {

    public static final String RETIRADA_NA_LOJA = "RETIRADA_NA_LOJA";
    /** Peso assumido para variante sem {@code pesoKg} cadastrado. */
    static final BigDecimal PESO_PADRAO_KG = new BigDecimal("0.300");

    private final CarrinhoRepository carrinhoRepository;
    private final LojaRepository lojaRepository;
    private final Map<String, ProvedorFrete> provedores;
    private final String provedorAtivo;

    public FreteService(CarrinhoRepository carrinhoRepository, LojaRepository lojaRepository, List<ProvedorFrete> provedores,
            @Value("${cactus.loja.frete.provedor:SIMULADOR}") String provedorAtivo) {
        this.carrinhoRepository = carrinhoRepository;
        this.lojaRepository = lojaRepository;
        this.provedores = provedores.stream().collect(Collectors.toMap(ProvedorFrete::nome, Function.identity()));
        this.provedorAtivo = provedorAtivo;
    }

    @Transactional(readOnly = true)
    public List<OpcaoFrete> cotar(String tokenCarrinho, String cepDestino) {
        Carrinho carrinho = carrinhoRepository.findByToken(tokenCarrinho)
                .orElseThrow(() -> NotFoundException.of("Carrinho", tokenCarrinho));
        return cotar(carrinho, cepDestino);
    }

    /** Opções para o carrinho: retirada na loja (grátis) + as do provedor. Exige CEP de 8 dígitos. */
    List<OpcaoFrete> cotar(Carrinho carrinho, String cepDestino) {
        String cep = normalizarCep(cepDestino);
        BigDecimal peso = BigDecimal.ZERO;
        BigDecimal valor = BigDecimal.ZERO;
        for (ItemCarrinho item : carrinho.getItens()) {
            BigDecimal pesoUnit = item.getVarianteProdutoLoja().getPesoKg() != null
                    ? item.getVarianteProdutoLoja().getPesoKg() : PESO_PADRAO_KG;
            peso = peso.add(pesoUnit.multiply(item.getQuantidade()));
            valor = valor.add(item.getPrecoUnitario().multiply(item.getQuantidade()));
        }
        ProvedorFrete provedor = provedores.get(provedorAtivo);
        if (provedor == null) {
            throw NotFoundException.of("Provedor de frete", provedorAtivo);
        }
        List<OpcaoFrete> opcoes = new ArrayList<>();
        opcoes.add(new OpcaoFrete(RETIRADA_NA_LOJA, "Retirada na loja", BigDecimal.ZERO.setScale(2), 0));
        BigDecimal limiteGratis = lojaRepository.findById(carrinho.getLojaId())
                .map(l -> l.getFreteGratisAcima()).orElse(null);
        boolean gratis = limiteGratis != null && valor.compareTo(limiteGratis) >= 0;
        for (OpcaoFrete o : provedor.cotar(cep, peso, valor)) {
            opcoes.add(gratis ? new OpcaoFrete(o.servico(), o.nome() + " (frete grátis)", BigDecimal.ZERO.setScale(2), o.prazoDias()) : o);
        }
        return opcoes;
    }

    /** Resolve o serviço escolhido no checkout; retirada dispensa CEP. Serviço inexistente → 422. */
    OpcaoFrete resolver(Carrinho carrinho, String servico, String cepDestino) {
        if (RETIRADA_NA_LOJA.equals(servico)) {
            return new OpcaoFrete(RETIRADA_NA_LOJA, "Retirada na loja", BigDecimal.ZERO.setScale(2), 0);
        }
        return cotar(carrinho, cepDestino).stream()
                .filter(o -> o.servico().equals(servico))
                .findFirst()
                .orElseThrow(() -> new BusinessException(LojaVirtualErrorCode.FRETE_SERVICO_INVALIDO));
    }

    private static String normalizarCep(String cep) {
        String digitos = cep == null ? "" : cep.replaceAll("\\D", "");
        if (digitos.length() != 8) {
            throw new BusinessException(LojaVirtualErrorCode.FRETE_CEP_INVALIDO);
        }
        return digitos;
    }
}
