package br.com.cactusdigital.erp.agentes.cobranca;

import br.com.cactusdigital.erp.agentes.agente.Agente;
import br.com.cactusdigital.erp.agentes.agente.AplicadorProposta;
import br.com.cactusdigital.erp.agentes.agente.ContextoAgente;
import br.com.cactusdigital.erp.agentes.agente.NovaProposta;
import br.com.cactusdigital.erp.agentes.agente.ResultadoAgente;
import br.com.cactusdigital.erp.agentes.caixa.FinanceiroClient;
import br.com.cactusdigital.erp.agentes.cliente.CadastroBaseClient;
import br.com.cactusdigital.erp.agentes.entity.AgenteProposta;
import br.com.cactusdigital.erp.agentes.entity.PoliticaAgente;
import br.com.cactusdigital.erp.agentes.service.PropostasExistentes;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Prioriza os clientes mais críticos em atraso e já deixa a mensagem de cobrança redigida (tom cordial, sem ameaça, sem
 * dado que o sistema não tem). Não envia nada: o gestor copia a mensagem e cobra pelo canal que preferir. A ordem de
 * prioridade vem de {@link PriorizadorCobranca}; cada cliente é lembrado de novo só depois de 14 dias.
 */
@Component
public class AgenteCobranca implements Agente, AplicadorProposta {

    public static final String CODIGO = "COBRANCA";
    public static final String TIPO = "COBRANCA_CLIENTE";

    private static final Logger log = LoggerFactory.getLogger(AgenteCobranca.class);
    private static final int TAMANHO_PAGINA = 100;
    private static final int MAX_PAGINAS = 10; // até 1.000 títulos por rodada (limite conhecido; sobe junto com um filtro de vencidos no financeiro)
    private static final int MAX_CLIENTES = 10;
    private static final int DIAS_ENTRE_LEMBRETES = 14;
    private static final NumberFormat MOEDA = NumberFormat.getCurrencyInstance(Locale.of("pt", "BR"));
    private static final BigDecimal CONFIANCA = new BigDecimal("0.90");

    private final FinanceiroClient financeiro;
    private final CadastroBaseClient cadastro;
    private final PropostasExistentes propostas;

    public AgenteCobranca(FinanceiroClient financeiro, CadastroBaseClient cadastro, PropostasExistentes propostas) {
        this.financeiro = financeiro;
        this.cadastro = cadastro;
        this.propostas = propostas;
    }

    @Override
    public String codigo() {
        return CODIGO;
    }

    @Override
    public String nome() {
        return "Cobrança";
    }

    @Override
    public String descricao() {
        return "Lista os clientes mais críticos em atraso (valor e tempo) e deixa pronta uma mensagem de cobrança cordial para você "
                + "enviar. Não envia nada e não altera títulos.";
    }

    @Override
    public PoliticaAgente politicaInicial() {
        return PoliticaAgente.SOMENTE_SUGERIR;
    }

    @Override
    public ResultadoAgente executar(ContextoAgente contexto) {
        Long empresaId = contexto.empresaId();
        List<FinanceiroClient.TituloReceber> titulos = new ArrayList<>();
        for (int pagina = 0; pagina < MAX_PAGINAS; pagina++) {
            FinanceiroClient.PaginaTitulos p = financeiro.titulosReceber(empresaId, pagina, TAMANHO_PAGINA);
            if (p == null || p.conteudo() == null || p.conteudo().isEmpty()) {
                break;
            }
            titulos.addAll(p.conteudo());
            if (p.ultimaPagina()) {
                break;
            }
        }
        long janela = LocalDate.now().toEpochDay() / DIAS_ENTRE_LEMBRETES;
        List<NovaProposta> novas = new ArrayList<>();
        var devedores = PriorizadorCobranca.priorizar(titulos, MAX_CLIENTES);
        for (var d : devedores) {
            long referencia = d.clienteId() * 100_000L + janela;
            if (propostas.jaPropos(empresaId, TIPO, referencia)) {
                continue;
            }
            novas.add(proposta(d, referencia, contexto));
        }
        return new ResultadoAgente(novas, titulos.size(), novas.size() + " cliente(s) para cobrar de " + devedores.size() + " em atraso.");
    }

    private NovaProposta proposta(PriorizadorCobranca.DevedorEmAtraso d, long referencia, ContextoAgente contexto) {
        String fato = "%d título(s) vencido(s), total atualizado de %s, o mais antigo com %d dia(s) de atraso."
                .formatted(d.titulos(), MOEDA.format(d.valorAtualizado()), d.maiorAtrasoDias());
        String mensagem = mensagem(d, contexto);
        String evidencia = "{\"clienteId\":%d,\"titulos\":%d,\"valorAtualizado\":%s,\"maiorAtrasoDias\":%d}"
                .formatted(d.clienteId(), d.titulos(), d.valorAtualizado().toPlainString(), d.maiorAtrasoDias());
        return new NovaProposta(TIPO, "CLIENTE", referencia, "Cobrar " + cadastro.nomeCliente(d.clienteId()).orElse("cliente #" + d.clienteId()) + " — " + MOEDA.format(d.valorAtualizado()),
                fato + "\nMensagem sugerida: " + mensagem, "{}", evidencia, CONFIANCA, null);
    }

    private String mensagem(PriorizadorCobranca.DevedorEmAtraso d, ContextoAgente contexto) {
        String padrao = "Olá! Identificamos %d título(s) em aberto no valor de %s. Podemos ajudar a regularizar? Responda esta mensagem e combinamos a melhor forma."
                .formatted(d.titulos(), MOEDA.format(d.valorAtualizado()));
        try {
            String texto = contexto.modelo().responder(
                    "Você redige mensagens de cobrança para WhatsApp de uma loja. Escreva UMA mensagem curta (até 3 frases), em português do "
                            + "Brasil, cordial e respeitosa, sem ameaça, sem citar nome do cliente (use apenas 'Olá!'), sem inventar dados. "
                            + "Use exatamente o valor e a quantidade informados.",
                    "Títulos vencidos: %d. Valor total: %s. Maior atraso: %d dias.".formatted(d.titulos(), MOEDA.format(d.valorAtualizado()), d.maiorAtrasoDias())).texto();
            return texto == null || texto.isBlank() ? padrao : texto.trim();
        } catch (RuntimeException e) {
            log.info("Modelo indisponível para redigir a cobrança; usando a mensagem padrão: {}", e.getMessage());
            return padrao;
        }
    }

    @Override
    public String tipo() {
        return TIPO;
    }

    @Override
    public void aplicar(AgenteProposta proposta, byte[] anexo, String contentType) {
        // informativo: nada a executar
    }

    @Override
    public void reverter(AgenteProposta proposta) {
        // informativo: nada a desfazer
    }
}
