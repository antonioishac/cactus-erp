package br.com.cactusdigital.erp.loja.frete;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Agrupa as linhas do carrinho em volumes simples (sem empacotamento 3D): linhas são acumuladas num mesmo volume
 * enquanto o peso real couber em {@link #PESO_MAXIMO_VOLUME_KG}; a base do volume é o maior comprimento e a maior
 * largura das linhas e a altura é a que preserva o volume (cm³) somado. Uma linha mais pesada que o limite é dividida
 * em volumes iguais. Dimensões são arredondadas para cima, em centímetros inteiros.
 */
public final class AgrupadorVolumes {

    /** Limite de peso por volume (Correios/transportadoras: 30 kg). */
    public static final BigDecimal PESO_MAXIMO_VOLUME_KG = new BigDecimal("30");

    private AgrupadorVolumes() {
    }

    public static List<VolumeFrete> agrupar(List<ItemFrete> itens) {
        List<VolumeFrete> volumes = new ArrayList<>();
        Acumulador atual = new Acumulador();
        for (ItemFrete item : itens) {
            BigDecimal peso = item.pesoKg().multiply(item.quantidade());
            BigDecimal cm3 = item.comprimentoCm().multiply(item.larguraCm()).multiply(item.alturaCm()).multiply(item.quantidade());
            if (peso.compareTo(PESO_MAXIMO_VOLUME_KG) > 0) {
                int partes = peso.divide(PESO_MAXIMO_VOLUME_KG, 0, RoundingMode.CEILING).intValueExact();
                for (int i = 0; i < partes; i++) {
                    Acumulador parte = new Acumulador();
                    parte.somar(peso.divide(BigDecimal.valueOf(partes), 3, RoundingMode.HALF_UP), cm3.divide(BigDecimal.valueOf(partes), 3, RoundingMode.HALF_UP),
                            item.comprimentoCm(), item.larguraCm(), item.alturaCm(), item.valorTotal().divide(BigDecimal.valueOf(partes), 2, RoundingMode.HALF_UP));
                    volumes.add(parte.fechar());
                }
                continue;
            }
            if (!atual.vazio() && atual.peso.add(peso).compareTo(PESO_MAXIMO_VOLUME_KG) > 0) {
                volumes.add(atual.fechar());
                atual = new Acumulador();
            }
            atual.somar(peso, cm3, item.comprimentoCm(), item.larguraCm(), item.alturaCm(), item.valorTotal());
        }
        if (!atual.vazio()) {
            volumes.add(atual.fechar());
        }
        return volumes;
    }

    private static final class Acumulador {
        BigDecimal peso = BigDecimal.ZERO;
        BigDecimal cm3 = BigDecimal.ZERO;
        BigDecimal valor = BigDecimal.ZERO;
        BigDecimal comprimento = BigDecimal.ZERO;
        BigDecimal largura = BigDecimal.ZERO;
        BigDecimal altura = BigDecimal.ZERO;
        boolean vazio = true;

        boolean vazio() {
            return vazio;
        }

        void somar(BigDecimal p, BigDecimal v, BigDecimal c, BigDecimal l, BigDecimal a, BigDecimal valorLinha) {
            peso = peso.add(p);
            cm3 = cm3.add(v);
            valor = valor.add(valorLinha);
            comprimento = comprimento.max(c);
            largura = largura.max(l);
            altura = altura.max(a);
            vazio = false;
        }

        VolumeFrete fechar() {
            BigDecimal base = comprimento.multiply(largura);
            BigDecimal alturaVolume = altura.max(cm3.divide(base, 1, RoundingMode.CEILING));
            return new VolumeFrete(peso.setScale(3, RoundingMode.HALF_UP), cima(comprimento), cima(largura), cima(alturaVolume),
                    valor.setScale(2, RoundingMode.HALF_UP));
        }

        private static int cima(BigDecimal v) {
            return v.setScale(0, RoundingMode.CEILING).intValueExact();
        }
    }
}
