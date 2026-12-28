package br.com.cactuserp.pdv.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Pedidos da loja/app desta filial, sempre online (via sincronizacao-service). Nada é gravado no banco do PDV:
 * pedido online não vira venda nem movimenta estoque aqui. Sem conexão, fica a última lista lida.
 */
@Service
public class PedidoLojaService {

    private static final String CAMINHO = "/api/v1/sync/pedidos-loja";

    public record Item(BigDecimal quantidade, String descricao, String observacao) {}

    public record Pedido(long id, String status, String proximaEtapa, boolean retirada, String cliente, String telefone,
                         String endereco, String formaPagamento, boolean receberNaEntrega, BigDecimal trocoPara,
                         BigDecimal total, List<Item> itens) {}

    private final ErpSincronizacaoClient erp;
    private final Long filialId;

    private volatile List<Pedido> ultimos = List.of();

    public PedidoLojaService(ErpSincronizacaoClient erp, @Value("${cactus.pdv.sync.loja-id:}") String filialId) {
        this.erp = erp;
        this.filialId = filialId == null || filialId.isBlank() ? null : Long.valueOf(filialId.trim());
    }

    public boolean configurado() {
        return erp.configurado() && filialId != null;
    }

    /** Última lista lida com sucesso (usada quando o ERP não responde). */
    public List<Pedido> ultimos() {
        return ultimos;
    }

    /** Chamada de rede: fora da thread da tela. */
    public List<Pedido> atualizar() {
        return ultimos = ler(erp.get(CAMINHO, Map.of("lojaId", filialId)));
    }

    public List<Pedido> avancar(Pedido pedido) {
        return ultimos = ler(erp.post(CAMINHO + "/" + pedido.id() + "/avancar?lojaId=" + filialId
                + "&etapa=" + pedido.proximaEtapa(), Map.of()));
    }

    /** O motivo leva o login do gerente que autorizou (o ERP guarda até 250 caracteres). */
    public List<Pedido> cancelar(Pedido pedido, String motivo, String gerente) {
        String texto = "Caixa, autorizado por " + gerente + ": " + motivo.strip();
        return ultimos = ler(erp.post(CAMINHO + "/" + pedido.id() + "/cancelar?lojaId=" + filialId,
                Map.of("motivo", texto.length() > 250 ? texto.substring(0, 250) : texto)));
    }

    static List<Pedido> ler(JsonNode json) {
        List<Pedido> lista = new ArrayList<>();
        for (JsonNode p : json) {
            List<Item> itens = new ArrayList<>();
            for (JsonNode i : p.path("itens")) {
                itens.add(new Item(i.path("quantidade").decimalValue(), texto(i, "descricao"), texto(i, "observacao")));
            }
            lista.add(new Pedido(p.path("id").asLong(), texto(p, "status"), texto(p, "proximaEtapa"),
                    p.path("retirada").asBoolean(), texto(p, "clienteNome"), texto(p, "telefone"), texto(p, "endereco"),
                    texto(p, "formaPagamento"), p.path("receberNaEntrega").asBoolean(),
                    p.hasNonNull("trocoPara") ? p.get("trocoPara").decimalValue() : null,
                    p.path("valorTotal").decimalValue(), itens));
        }
        return List.copyOf(lista);
    }

    private static String texto(JsonNode no, String campo) {
        return no.hasNonNull(campo) ? no.get(campo).asText() : "";
    }

    /** Comanda de produção (não é documento fiscal). */
    public static byte[] comanda(Pedido p) {
        EscPosBuilder b = new EscPosBuilder().inicializar();
        b.alinhamento(1).negrito(true).linha("PEDIDO " + p.id() + (p.retirada() ? " - RETIRADA" : " - ENTREGA"))
                .negrito(false).alinhamento(0).separador();
        for (Item i : p.itens()) {
            b.negrito(true).linha(quantidade(i.quantidade()) + "x " + i.descricao()).negrito(false);
            if (!i.observacao().isBlank()) {
                b.linha("   OBS: " + i.observacao());
            }
        }
        b.separador().linha(p.cliente() + " " + p.telefone());
        if (!p.endereco().isBlank()) {
            b.linha(p.endereco());
        }
        b.negrito(true).linha(pagamento(p)).negrito(false);
        b.novaLinha().novaLinha().cortarPapel();
        return b.build();
    }

    public static String pagamento(Pedido p) {
        if (!p.receberNaEntrega()) {
            return "PAGO - " + dinheiro(p.total());
        }
        return "RECEBER " + dinheiro(p.total()) + " (" + p.formaPagamento() + ")"
                + (p.trocoPara() == null ? "" : " - troco para " + dinheiro(p.trocoPara()));
    }

    public static String quantidade(BigDecimal q) {
        return q.stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String dinheiro(BigDecimal v) {
        return "R$ " + v.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ',');
    }
}
