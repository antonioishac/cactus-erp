package br.com.cactusdigital.erp.sincronizacao.service;

import br.com.cactusdigital.erp.sincronizacao.entity.TipoRegistroSincronizacao;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * Decide se um {@code idOrigem} repetido é reenvio do mesmo registro ou outro registro com o mesmo id
 * (banco do PDV recriado, restaurado ou limpo). Compara só o que não muda depois que a operação existe:
 * o PDV remonta o payload a cada envio, e situação, dados fiscais e vínculos podem ter mudado entre um
 * envio e o reenvio. Campo ausente de um dos lados (PDV antigo) não conta.
 */
final class IdentidadeRegistroPdv {

    private IdentidadeRegistroPdv() {
    }

    static boolean mesmoRegistro(TipoRegistroSincronizacao tipo, JsonNode recebidoAntes, JsonNode agora) {
        return campos(tipo).stream().allMatch(campo -> iguais(recebidoAntes.get(campo), agora.get(campo)))
                && (tipo != TipoRegistroSincronizacao.VENDA_PDV || mesmosItens(recebidoAntes.get("itens"), agora.get("itens")));
    }

    private static List<String> campos(TipoRegistroSincronizacao tipo) {
        return switch (tipo) {
            case ABERTURA_CAIXA -> List.of("pdvCaixaId", "dataAbertura", "valorFundoInicial", "origemCriadoEm");
            case SUPRIMENTO, SANGRIA -> List.of("pdvCaixaId", "valor", "dataMovimento", "origemCriadoEm");
            case VENDA_PDV -> List.of("pdvCaixaId", "dataHoraVenda", "valorFinal");
            case DEVOLUCAO_PDV -> List.of("vendaIdOrigem", "numeroItem", "quantidadeDevolvida", "valorDevolvido", "dataHoraDevolucao");
            case CANCELAMENTO_VENDA_PDV -> List.of("vendaIdOrigem", "dataHoraCancelamento");
            case FIADO_LANCAMENTO -> List.of("clienteId", "tipoLancamento", "valor", "dataLancamento", "origemCriadoEm");
            case ESTOQUE_MOVIMENTO -> List.of("produtoId", "tipoMovimento", "quantidade", "vendaItemPdv", "origemCriadoEm");
            case CONFERENCIA_CAIXA -> List.of("pdvCaixaId", "dataConferencia", "valorDivergenciaDinheiro", "origemCriadoEm");
            case FECHAMENTO_CAIXA -> List.of("pdvCaixaId", "dataAbertura", "dataFechamento");
            case LOG_ERRO_PDV -> List.of("codigo", "dataHora");
            case INTERVENCAO_PDV -> List.of("dataSolicitacao", "tipo");
        };
    }

    private static boolean mesmosItens(JsonNode antes, JsonNode agora) {
        if (antes == null || agora == null) {
            return true;
        }
        if (antes.size() != agora.size()) {
            return false;
        }
        for (int i = 0; i < antes.size(); i++) {
            if (!iguais(antes.get(i).get("quantidade"), agora.get(i).get("quantidade"))) {
                return false;
            }
        }
        return true;
    }

    private static boolean iguais(JsonNode antes, JsonNode agora) {
        if (antes == null || agora == null) {
            return true;
        }
        if (antes.isNumber() && agora.isNumber()) {
            return antes.decimalValue().compareTo(agora.decimalValue()) == 0;
        }
        return antes.equals(agora);
    }
}
