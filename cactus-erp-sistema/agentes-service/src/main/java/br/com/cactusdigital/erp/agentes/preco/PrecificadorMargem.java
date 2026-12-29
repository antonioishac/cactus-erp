package br.com.cactusdigital.erp.agentes.preco;

import br.com.cactusdigital.erp.agentes.config.PrecoMargemProperties;
import br.com.cactusdigital.erp.agentes.config.PrecoMargemProperties.Arredondamento;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * Regras determinísticas do agente de preço (o modelo não decide preço algum). Margem = (preço − custo) ÷ preço.
 * Custo efetivo = o maior entre o custo de formação e o preço da última compra (se a última compra subiu, é ele que
 * reflete o custo de repor). Prioridade: margem abaixo do mínimo (custo subiu ou não) → promoção de estoque parado.
 */
public final class PrecificadorMargem {

    public enum Motivo { CUSTO_SUBIU, MARGEM_BAIXA, ESTOQUE_PARADO, MARGEM_FICHA }

    public record Produto(Long id, String nome, BigDecimal custo, BigDecimal ultimaCompra, BigDecimal preco) {
    }

    /** Estoque parado do produto no período (nulo se o produto gira normalmente). */
    public record Parado(BigDecimal quantidade, BigDecimal valorImobilizado) {
    }

    public record Sugestao(Long produtoId, String produtoNome, Motivo motivo, BigDecimal custoEfetivo, BigDecimal precoAtual,
            BigDecimal precoSugerido, BigDecimal margemAtual, BigDecimal margemSugerida, BigDecimal quantidadeParada,
            String justificativa) {
    }

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final BigDecimal UM = BigDecimal.ONE;

    private PrecificadorMargem() {
    }

    public static BigDecimal margem(BigDecimal preco, BigDecimal custo) {
        return preco.subtract(custo).divide(preco, 4, RoundingMode.HALF_UP);
    }

    public static BigDecimal custoEfetivo(Produto p) {
        BigDecimal custo = p.custo() != null && p.custo().signum() > 0 ? p.custo() : null;
        BigDecimal compra = p.ultimaCompra() != null && p.ultimaCompra().signum() > 0 ? p.ultimaCompra() : null;
        if (custo == null) {
            return compra;
        }
        return compra != null && compra.compareTo(custo) > 0 ? compra : custo;
    }

    /** Vazio = nada a sugerir (sem custo/preço para calcular, margem saudável, ou a regra não cabe nos limites). */
    public static Optional<Sugestao> avaliar(Produto p, Parado parado, PrecoMargemProperties cfg) {
        BigDecimal custo = custoEfetivo(p);
        if (custo == null || p.preco() == null || p.preco().signum() <= 0) {
            return Optional.empty();
        }
        BigDecimal margemAtual = margem(p.preco(), custo);
        if (margemAtual.compareTo(cfg.margemMinima()) < 0) {
            return reajuste(p, custo, margemAtual, cfg);
        }
        if (parado != null && parado.quantidade() != null && parado.quantidade().signum() > 0) {
            return promocao(p, parado, custo, margemAtual, cfg);
        }
        return Optional.empty();
    }

    private static Optional<Sugestao> reajuste(Produto p, BigDecimal custo, BigDecimal margemAtual, PrecoMargemProperties cfg) {
        boolean custoSubiu = p.custo() != null && p.ultimaCompra() != null
                && p.ultimaCompra().compareTo(p.custo().multiply(UM.add(cfg.toleranciaCusto()))) > 0;
        BigDecimal alvo = custo.divide(UM.subtract(cfg.margemAlvo()), 6, RoundingMode.HALF_UP);
        BigDecimal teto = p.preco().multiply(UM.add(cfg.reajusteMaximo()));
        boolean limitadoPeloTeto = alvo.compareTo(teto) > 0;
        BigDecimal preco = arredondar(limitadoPeloTeto ? teto : alvo, true, cfg.arredondamento());
        if (preco.compareTo(teto) > 0) {
            preco = arredondar(teto, false, cfg.arredondamento());
        }
        if (preco.compareTo(p.preco()) <= 0) {
            return Optional.empty();
        }
        BigDecimal margemNova = margem(preco, custo);
        StringBuilder j = new StringBuilder();
        if (custoSubiu) {
            j.append("O custo de reposição subiu (última compra %s contra custo de formação %s) e a margem caiu para %s."
                    .formatted(moeda(p.ultimaCompra()), moeda(p.custo()), pct(margemAtual)));
        } else {
            j.append("A margem atual (%s) está abaixo do mínimo configurado (%s) sobre o custo de %s."
                    .formatted(pct(margemAtual), pct(cfg.margemMinima()), moeda(custo)));
        }
        j.append(" Preço sugerido %s leva a margem a %s".formatted(moeda(preco), pct(margemNova)));
        if (limitadoPeloTeto) {
            j.append(", limitado ao teto de reajuste de %s por vez (a margem alvo de %s pede mais; reajuste em duas etapas)"
                    .formatted(pct(cfg.reajusteMaximo()), pct(cfg.margemAlvo())));
        } else {
            j.append(" (alvo %s)".formatted(pct(cfg.margemAlvo())));
        }
        j.append('.');
        return Optional.of(new Sugestao(p.id(), p.nome(), custoSubiu ? Motivo.CUSTO_SUBIU : Motivo.MARGEM_BAIXA, custo, p.preco(),
                preco, margemAtual, margemNova, null, j.toString()));
    }

    private static Optional<Sugestao> promocao(Produto p, Parado parado, BigDecimal custo, BigDecimal margemAtual, PrecoMargemProperties cfg) {
        BigDecimal piso = custo.divide(UM.subtract(cfg.margemPisoPromocao()), 6, RoundingMode.HALF_UP);
        BigDecimal desejado = p.preco().multiply(UM.subtract(cfg.descontoPromocao()));
        BigDecimal preco = arredondarProximo(desejado, cfg.arredondamento());
        if (preco.compareTo(p.preco()) >= 0) {
            preco = arredondar(desejado, false, cfg.arredondamento());
        }
        boolean noPiso = false;
        if (preco.compareTo(piso) < 0) {
            preco = arredondar(piso, true, cfg.arredondamento());
            noPiso = true;
        }
        if (preco.compareTo(p.preco()) >= 0) {
            return Optional.empty();
        }
        BigDecimal margemNova = margem(preco, custo);
        String j = ("Sem saída no período analisado, com %s em estoque (%s imobilizados). Promoção sugerida de %s para %s "
                + "(margem de %s para %s)%s. O preço novo fica no cadastro até você voltar o valor.")
                .formatted(parado.quantidade().stripTrailingZeros().toPlainString(),
                        parado.valorImobilizado() != null ? moeda(parado.valorImobilizado()) : "valor não informado",
                        moeda(p.preco()), moeda(preco), pct(margemAtual), pct(margemNova),
                        noPiso ? ", travada na margem mínima de promoção de " + pct(cfg.margemPisoPromocao()) : "");
        return Optional.of(new Sugestao(p.id(), p.nome(), Motivo.ESTOQUE_PARADO, custo, p.preco(), preco, margemAtual, margemNova,
                parado.quantidade(), j));
    }

    /** Arredonda para o preço "psicológico" (X,90 / X,99); {@code paraCima} escolhe o vizinho acima ou abaixo. */
    static BigDecimal arredondar(BigDecimal valor, boolean paraCima, Arredondamento tipo) {
        RoundingMode modo = paraCima ? RoundingMode.CEILING : RoundingMode.FLOOR;
        BigDecimal simples = valor.setScale(2, modo);
        if (tipo == Arredondamento.NENHUM) {
            return simples;
        }
        BigDecimal terminacao = tipo == Arredondamento.FINAL_90 ? new BigDecimal("0.90") : new BigDecimal("0.99");
        BigDecimal inteiro = valor.subtract(terminacao).setScale(0, modo);
        BigDecimal candidato = inteiro.add(terminacao);
        if (candidato.signum() <= 0) {
            return simples.max(new BigDecimal("0.01"));
        }
        return candidato.setScale(2, RoundingMode.UNNECESSARY);
    }

    /** Vizinho psicológico mais próximo (acima ou abaixo): numa promoção, descer sempre para o X,90 de baixo daria desconto maior que o pedido. */
    static BigDecimal arredondarProximo(BigDecimal valor, Arredondamento tipo) {
        BigDecimal abaixo = arredondar(valor, false, tipo);
        BigDecimal acima = arredondar(valor, true, tipo);
        return valor.subtract(abaixo).compareTo(acima.subtract(valor)) < 0 ? abaixo : acima;
    }

    private static String moeda(BigDecimal v) {
        return "R$ " + v.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }

    private static String pct(BigDecimal fracao) {
        return fracao.multiply(CEM).setScale(1, RoundingMode.HALF_UP).toPlainString().replace('.', ',') + "%";
    }
}
