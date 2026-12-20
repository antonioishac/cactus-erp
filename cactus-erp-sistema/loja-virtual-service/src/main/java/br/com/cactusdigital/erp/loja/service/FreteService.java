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
    private final FreteRegraService regras;
    private final ConfiguracaoLojaService configuracao;

    public FreteService(CarrinhoRepository carrinhoRepository, LojaRepository lojaRepository, List<ProvedorFrete> provedores,
            @Value("${cactus.loja.frete.provedor:SIMULADOR}") String provedorAtivo, FreteRegraService regras,
            ConfiguracaoLojaService configuracao) {
        this.regras = regras;
        this.configuracao = configuracao;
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
        BigDecimal peso = BigDecimal.ZERO;
        BigDecimal valor = BigDecimal.ZERO;
        for (ItemCarrinho item : carrinho.getItens()) {
            BigDecimal pesoUnit = item.getVarianteProdutoLoja().getPesoKg() != null
                    ? item.getVarianteProdutoLoja().getPesoKg() : PESO_PADRAO_KG;
            peso = peso.add(pesoUnit.multiply(item.getQuantidade()));
            valor = valor.add(item.getPrecoUnitario().multiply(item.getQuantidade()));
        }
        Cotacao cotacao = consultar(carrinho.getLojaId(), cepDestino, peso, valor);
        List<OpcaoFrete> opcoes = new ArrayList<>();
        if (cotacao.retiradaAtiva()) {
            opcoes.add(retirada());
        }
        for (OpcaoFrete o : cotacao.doProvedor()) {
            opcoes.add(cotacao.gratis()
                    ? new OpcaoFrete(o.servico(), o.nome() + " (frete grátis)", BigDecimal.ZERO.setScale(2), o.prazoDias()) : o);
        }
        return opcoes;
    }

    /**
     * Cotação do provedor para um peso/valor, sem carrinho (vitrine pública). As regras de frete grátis são as mesmas
     * do checkout, que recalcula tudo no servidor.
     *
     * @param doProvedor valores originais do provedor, sem o frete grátis aplicado
     * @param limiteGratis limite da loja ({@code null} = sem frete grátis)
     */
    public Cotacao consultar(Long lojaId, String cepDestino, BigDecimal peso, BigDecimal valor) {
        String cep = normalizarCep(cepDestino);
        ProvedorFrete provedor = provedores.get(provedorAtivo);
        if (provedor == null) {
            throw NotFoundException.of("Provedor de frete", provedorAtivo);
        }
        BigDecimal limite = lojaRepository.findById(lojaId).map(l -> l.getFreteGratisAcima()).orElse(null);
        boolean gratis = limite != null && valor.compareTo(limite) >= 0;
        List<OpcaoFrete> todas = new ArrayList<>(provedor.cotar(cep, peso, valor));
        todas.addAll(regras.opcoes(lojaId, cep, peso, valor));
        return new Cotacao(cep, limite, gratis, todas, configuracao.da(lojaId).isRetiradaAtiva());
    }

    /** {@code doProvedor} inclui as regras de frete próprias da loja; {@code retiradaAtiva} vem da configuração da loja. */
    public record Cotacao(String cep, BigDecimal limiteGratis, boolean gratis, List<OpcaoFrete> doProvedor, boolean retiradaAtiva) {
    }

    public static OpcaoFrete retirada() {
        return new OpcaoFrete(RETIRADA_NA_LOJA, "Retirada na loja", BigDecimal.ZERO.setScale(2), 0);
    }

    /** Resolve o serviço escolhido no checkout; retirada dispensa CEP. Serviço inexistente → 422. */
    OpcaoFrete resolver(Carrinho carrinho, String servico, String cepDestino) {
        if (RETIRADA_NA_LOJA.equals(servico)) {
            if (!configuracao.da(carrinho.getLojaId()).isRetiradaAtiva()) {
                throw new BusinessException(LojaVirtualErrorCode.FRETE_SERVICO_INVALIDO);
            }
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
