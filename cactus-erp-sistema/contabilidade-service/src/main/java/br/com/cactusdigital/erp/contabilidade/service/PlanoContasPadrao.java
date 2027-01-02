package br.com.cactusdigital.erp.contabilidade.service;

import static br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida.DESCONTO;
import static br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida.JUROS;
import static br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida.MULTA;
import static br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida.PRINCIPAL;
import static br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida.TOTAL;
import static br.com.cactusdigital.erp.contabilidade.entity.TipoPartida.CREDITO;
import static br.com.cactusdigital.erp.contabilidade.entity.TipoPartida.DEBITO;

import br.com.cactusdigital.erp.contabilidade.entity.BaseValorPartida;
import br.com.cactusdigital.erp.contabilidade.entity.EventoContabil;
import br.com.cactusdigital.erp.contabilidade.entity.NaturezaConta;
import br.com.cactusdigital.erp.contabilidade.entity.TipoContaContabil;
import br.com.cactusdigital.erp.contabilidade.entity.TipoPartida;
import java.util.ArrayList;
import java.util.List;

/**
 * Modelo de plano de contas e de regras por evento (na linha dos planos simplificados da ITG 1000), para comércio e
 * produção de pequeno porte. O contador ajusta depois; decisões e limites em
 * {@code docs/claude/parecer-contabil-fiscal.md}. A conta pai é o código sem o último nível.
 */
final class PlanoContasPadrao {

    record Conta(String codigo, String nome, TipoContaContabil tipo, NaturezaConta natureza, boolean analitica) {

        String codigoPai() {
            int ponto = codigo.lastIndexOf('.');
            return ponto < 0 ? null : codigo.substring(0, ponto);
        }
    }

    record Partida(TipoPartida tipo, String conta, BaseValorPartida base) {}

    record Regra(EventoContabil evento, String descricao, String historico, List<Partida> partidas) {}

    static final String CAIXA_BANCOS = "1.1.1.02";
    static final String CLIENTES = "1.1.2.01";
    static final String ESTOQUES = "1.1.3.01";
    static final String EM_ELABORACAO = "1.1.3.02";
    static final String ACABADOS = "1.1.3.03";
    static final String FORNECEDORES = "2.1.1.01";
    static final String RECEITA_VENDAS = "4.1.1.01";
    static final String JUROS_ATIVOS = "4.2.1.01";
    static final String MULTAS_RECEBIDAS = "4.2.1.02";
    static final String DESCONTOS_OBTIDOS = "4.2.1.03";
    static final String CUSTOS_APLICADOS = "5.1.2.01";
    static final String JUROS_PASSIVOS = "5.3.1.01";
    static final String MULTAS_PAGAS = "5.3.1.02";
    static final String DESCONTOS_CONCEDIDOS = "5.3.1.03";
    static final String TAXAS_CARTAO = "5.3.1.04";

    private PlanoContasPadrao() {
    }

    /** Pais sempre antes dos filhos. */
    static List<Conta> contas() {
        List<Conta> c = new ArrayList<>();
        sintetica(c, "1", "ATIVO", TipoContaContabil.ATIVO);
        sintetica(c, "1.1", "ATIVO CIRCULANTE", TipoContaContabil.ATIVO);
        sintetica(c, "1.1.1", "Caixa e Equivalentes de Caixa", TipoContaContabil.ATIVO);
        analitica(c, "1.1.1.01", "Caixa", TipoContaContabil.ATIVO);
        analitica(c, CAIXA_BANCOS, "Bancos Conta Movimento", TipoContaContabil.ATIVO);
        sintetica(c, "1.1.2", "Contas a Receber", TipoContaContabil.ATIVO);
        analitica(c, CLIENTES, "Clientes (duplicatas, cartões e PIX a receber)", TipoContaContabil.ATIVO);
        sintetica(c, "1.1.3", "Estoques", TipoContaContabil.ATIVO);
        analitica(c, ESTOQUES, "Estoque de Mercadorias e Matérias-Primas", TipoContaContabil.ATIVO);
        analitica(c, EM_ELABORACAO, "Produtos em Elaboração", TipoContaContabil.ATIVO);
        analitica(c, ACABADOS, "Produtos Acabados", TipoContaContabil.ATIVO);
        sintetica(c, "1.1.4", "Tributos a Recuperar", TipoContaContabil.ATIVO);
        analitica(c, "1.1.4.01", "ICMS a Recuperar", TipoContaContabil.ATIVO);
        analitica(c, "1.1.4.02", "IBS e CBS a Recuperar", TipoContaContabil.ATIVO);
        sintetica(c, "1.2", "ATIVO NÃO CIRCULANTE", TipoContaContabil.ATIVO);
        sintetica(c, "1.2.1", "Imobilizado", TipoContaContabil.ATIVO);
        analitica(c, "1.2.1.01", "Móveis, Máquinas e Equipamentos", TipoContaContabil.ATIVO);
        c.add(new Conta("1.2.1.09", "(-) Depreciação Acumulada", TipoContaContabil.ATIVO, NaturezaConta.CREDORA, true));

        sintetica(c, "2", "PASSIVO", TipoContaContabil.PASSIVO);
        sintetica(c, "2.1", "PASSIVO CIRCULANTE", TipoContaContabil.PASSIVO);
        sintetica(c, "2.1.1", "Fornecedores", TipoContaContabil.PASSIVO);
        analitica(c, FORNECEDORES, "Fornecedores Nacionais", TipoContaContabil.PASSIVO);
        sintetica(c, "2.1.2", "Obrigações Tributárias", TipoContaContabil.PASSIVO);
        analitica(c, "2.1.2.01", "Simples Nacional a Recolher", TipoContaContabil.PASSIVO);
        analitica(c, "2.1.2.02", "ICMS a Recolher", TipoContaContabil.PASSIVO);
        analitica(c, "2.1.2.03", "PIS e COFINS a Recolher (até 2026)", TipoContaContabil.PASSIVO);
        analitica(c, "2.1.2.04", "IBS a Recolher", TipoContaContabil.PASSIVO);
        analitica(c, "2.1.2.05", "CBS a Recolher", TipoContaContabil.PASSIVO);
        sintetica(c, "2.1.3", "Obrigações Trabalhistas", TipoContaContabil.PASSIVO);
        analitica(c, "2.1.3.01", "Salários e Encargos a Pagar", TipoContaContabil.PASSIVO);
        sintetica(c, "2.1.4", "Empréstimos e Financiamentos", TipoContaContabil.PASSIVO);
        analitica(c, "2.1.4.01", "Empréstimos Bancários", TipoContaContabil.PASSIVO);

        sintetica(c, "3", "PATRIMÔNIO LÍQUIDO", TipoContaContabil.PATRIMONIO_LIQUIDO);
        sintetica(c, "3.1", "Capital e Resultados", TipoContaContabil.PATRIMONIO_LIQUIDO);
        sintetica(c, "3.1.1", "Capital Social e Lucros", TipoContaContabil.PATRIMONIO_LIQUIDO);
        analitica(c, "3.1.1.01", "Capital Social", TipoContaContabil.PATRIMONIO_LIQUIDO);
        analitica(c, "3.1.1.02", "Lucros ou Prejuízos Acumulados", TipoContaContabil.PATRIMONIO_LIQUIDO);

        sintetica(c, "4", "RECEITAS", TipoContaContabil.RECEITA);
        sintetica(c, "4.1", "RECEITA OPERACIONAL", TipoContaContabil.RECEITA);
        sintetica(c, "4.1.1", "Receita Bruta", TipoContaContabil.RECEITA);
        analitica(c, RECEITA_VENDAS, "Receita de Venda de Mercadorias e Produtos", TipoContaContabil.RECEITA);
        sintetica(c, "4.1.2", "Deduções da Receita", TipoContaContabil.RECEITA);
        c.add(new Conta("4.1.2.01", "(-) Devoluções e Abatimentos", TipoContaContabil.RECEITA, NaturezaConta.DEVEDORA, true));
        c.add(new Conta("4.1.2.02", "(-) Tributos sobre Vendas", TipoContaContabil.RECEITA, NaturezaConta.DEVEDORA, true));
        sintetica(c, "4.2", "RECEITAS FINANCEIRAS", TipoContaContabil.RECEITA);
        sintetica(c, "4.2.1", "Juros, Multas e Descontos Obtidos", TipoContaContabil.RECEITA);
        analitica(c, JUROS_ATIVOS, "Juros Recebidos", TipoContaContabil.RECEITA);
        analitica(c, MULTAS_RECEBIDAS, "Multas Recebidas", TipoContaContabil.RECEITA);
        analitica(c, DESCONTOS_OBTIDOS, "Descontos Obtidos", TipoContaContabil.RECEITA);

        sintetica(c, "5", "CUSTOS E DESPESAS", TipoContaContabil.DESPESA);
        sintetica(c, "5.1", "CUSTOS", TipoContaContabil.DESPESA);
        sintetica(c, "5.1.1", "Custo das Vendas", TipoContaContabil.DESPESA);
        analitica(c, "5.1.1.01", "Custo das Mercadorias e Produtos Vendidos", TipoContaContabil.DESPESA);
        sintetica(c, "5.1.2", "Custos de Produção Aplicados", TipoContaContabil.DESPESA);
        c.add(new Conta(CUSTOS_APLICADOS, "(-) Mão de Obra e Máquina Aplicadas à Produção", TipoContaContabil.DESPESA,
                NaturezaConta.CREDORA, true));
        sintetica(c, "5.2", "DESPESAS OPERACIONAIS", TipoContaContabil.DESPESA);
        sintetica(c, "5.2.1", "Despesas Administrativas e de Vendas", TipoContaContabil.DESPESA);
        analitica(c, "5.2.1.01", "Salários e Encargos", TipoContaContabil.DESPESA);
        analitica(c, "5.2.1.02", "Aluguel, Energia e Telecomunicações", TipoContaContabil.DESPESA);
        analitica(c, "5.2.1.03", "Outras Despesas Operacionais", TipoContaContabil.DESPESA);
        sintetica(c, "5.3", "DESPESAS FINANCEIRAS", TipoContaContabil.DESPESA);
        sintetica(c, "5.3.1", "Juros, Multas, Descontos e Taxas", TipoContaContabil.DESPESA);
        analitica(c, JUROS_PASSIVOS, "Juros Pagos", TipoContaContabil.DESPESA);
        analitica(c, MULTAS_PAGAS, "Multas Pagas", TipoContaContabil.DESPESA);
        analitica(c, DESCONTOS_CONCEDIDOS, "Descontos Concedidos", TipoContaContabil.DESPESA);
        analitica(c, TAXAS_CARTAO, "Taxas de Cartão e PIX", TipoContaContabil.DESPESA);
        return c;
    }

    static List<Regra> regras() {
        return List.of(
                par(EventoContabil.VENDA_FATURADA, "Venda faturada", "Venda {documento}", CLIENTES, RECEITA_VENDAS),
                par(EventoContabil.PDV_VENDA_FATURADA, "Venda no PDV", "Venda PDV {documento}", CLIENTES, RECEITA_VENDAS),
                par(EventoContabil.COMPRA_RECEBIDA, "Compra recebida", "Compra {documento}", ESTOQUES, FORNECEDORES),
                par(EventoContabil.COMPRA_DEVOLVIDA, "Devolução a fornecedor", "Devolução de compra {documento}",
                        FORNECEDORES, ESTOQUES),
                new Regra(EventoContabil.CONTA_RECEBER_BAIXADA, "Recebimento de título", "Recebimento {documento}", List.of(
                        new Partida(DEBITO, CAIXA_BANCOS, TOTAL), new Partida(DEBITO, DESCONTOS_CONCEDIDOS, DESCONTO),
                        new Partida(CREDITO, CLIENTES, PRINCIPAL), new Partida(CREDITO, JUROS_ATIVOS, JUROS),
                        new Partida(CREDITO, MULTAS_RECEBIDAS, MULTA))),
                new Regra(EventoContabil.CONTA_PAGAR_BAIXADA, "Pagamento de título", "Pagamento {documento}", List.of(
                        new Partida(DEBITO, FORNECEDORES, PRINCIPAL), new Partida(DEBITO, JUROS_PASSIVOS, JUROS),
                        new Partida(DEBITO, MULTAS_PAGAS, MULTA), new Partida(CREDITO, CAIXA_BANCOS, TOTAL),
                        new Partida(CREDITO, DESCONTOS_OBTIDOS, DESCONTO))),
                new Regra(EventoContabil.RECEBIVEL_CARTAO_BAIXADO, "Repasse de cartão/PIX", "Repasse {documento}", List.of(
                        new Partida(DEBITO, CAIXA_BANCOS, TOTAL), new Partida(DEBITO, TAXAS_CARTAO, DESCONTO),
                        new Partida(CREDITO, CLIENTES, PRINCIPAL), new Partida(CREDITO, JUROS_ATIVOS, JUROS),
                        new Partida(CREDITO, MULTAS_RECEBIDAS, MULTA))),
                par(EventoContabil.PRODUCAO_CONSUMO, "Consumo de material na produção", "Consumo de produção {documento}",
                        EM_ELABORACAO, ESTOQUES),
                par(EventoContabil.PRODUCAO_TRANSFORMACAO, "Mão de obra e máquina aplicadas",
                        "Transformação {documento}", EM_ELABORACAO, CUSTOS_APLICADOS),
                par(EventoContabil.PRODUCAO_ENTRADA, "Entrada do produto acabado", "Produto acabado {documento}",
                        ACABADOS, EM_ELABORACAO));
    }

    private static Regra par(EventoContabil evento, String descricao, String historico, String debito, String credito) {
        return new Regra(evento, descricao, historico,
                List.of(new Partida(DEBITO, debito, TOTAL), new Partida(CREDITO, credito, TOTAL)));
    }

    private static void sintetica(List<Conta> contas, String codigo, String nome, TipoContaContabil tipo) {
        contas.add(new Conta(codigo, nome, tipo, natureza(tipo), false));
    }

    private static void analitica(List<Conta> contas, String codigo, String nome, TipoContaContabil tipo) {
        contas.add(new Conta(codigo, nome, tipo, natureza(tipo), true));
    }

    private static NaturezaConta natureza(TipoContaContabil tipo) {
        return tipo == TipoContaContabil.ATIVO || tipo == TipoContaContabil.DESPESA
                ? NaturezaConta.DEVEDORA : NaturezaConta.CREDORA;
    }
}
