package br.com.cactusdigital.erp.producao.service;

import br.com.cactusdigital.erp.producao.client.Contabilidade;
import br.com.cactusdigital.erp.producao.entity.Apontamento;
import br.com.cactusdigital.erp.producao.entity.SituacaoApontamento;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Matéria-prima (consumo) e mão de obra/máquina (transformação) → produto em processo → acabado (entrada). As contas vêm das regras de contabilização da
 * empresa; sem regra nada é lançado. Chamado depois do commit do estoque e seguro de repetir.
 */
@Component
@RequiredArgsConstructor
public class ContabilizacaoProducao {

    static final String CONSUMO = "PRODUCAO_CONSUMO";
    static final String ENTRADA = "PRODUCAO_ENTRADA";

    static final String TRANSFORMACAO = "PRODUCAO_TRANSFORMACAO";

    private final Contabilidade contabilidade;

    /** Retrato do apontamento, lido dentro da transação. */
    record Fato(Long empresaId, Long apontamentoId, Long ordemId, SituacaoApontamento situacao, BigDecimal material,
            BigDecimal transformacao, boolean custoCompleto, boolean temAcabado, LocalDate data) {

        static Fato de(Apontamento a) {
            LocalDate data = a.getDataCriacao().atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate();
            return new Fato(a.getOrdem().getEmpresaId(), a.getId(), a.getOrdem().getId(), a.getSituacao(),
                    a.getCustoMaterial().setScale(2, RoundingMode.HALF_UP),
                    a.getCustoOperacao().setScale(2, RoundingMode.HALF_UP), a.isCustoCompleto(),
                    a.getQuantidadeBoa().signum() > 0, data);
        }
    }

    /** @return o aviso a gravar no apontamento ({@code null} quando está tudo lançado). */
    String sincronizar(Fato fato) {
        List<String> avisos = new ArrayList<>();
        if (fato.situacao() == SituacaoApontamento.ESTORNADO) {
            adicionar(avisos, contabilidade.estornar(fato.empresaId(), ENTRADA, fato.apontamentoId()));
            adicionar(avisos, contabilidade.estornar(fato.empresaId(), TRANSFORMACAO, fato.apontamentoId()));
            adicionar(avisos, contabilidade.estornar(fato.empresaId(), CONSUMO, fato.apontamentoId()));
        } else if (fato.material().add(fato.transformacao()).signum() <= 0) {
            avisos.add("Não contabilizado: consumo sem custo");
        } else {
            if (fato.material().signum() > 0) {
                adicionar(avisos, lancar(fato, CONSUMO, fato.material()));
            }
            String semTransformacao = fato.transformacao().signum() > 0
                    ? lancar(fato, TRANSFORMACAO, fato.transformacao())
                    : null;
            adicionar(avisos, semTransformacao);
            // só refugo: o custo fica em produto em processo
            if (fato.temAcabado()) {
                // o valor de um lançamento não muda depois: a entrada só vai quando o custo estiver completo
                if (semTransformacao != null) {
                    avisos.add("Entrada do acabado aguarda o custo de transformação");
                } else {
                    adicionar(avisos, lancar(fato, ENTRADA, fato.material().add(fato.transformacao())));
                }
            }
            if (!fato.custoCompleto()) {
                avisos.add("Custo incompleto: há insumo sem custo fora do valor contábil");
            }
        }
        if (avisos.isEmpty()) {
            return null;
        }
        String texto = String.join("; ", avisos);
        return texto.length() > 500 ? texto.substring(0, 500) : texto;
    }

    private String lancar(Fato fato, String evento, BigDecimal valor) {
        return contabilidade.contabilizar(new Contabilidade.Evento(fato.empresaId(), evento, fato.apontamentoId(),
                valor, fato.data(), "OP-" + fato.ordemId()));
    }

    private static void adicionar(List<String> avisos, String aviso) {
        if (aviso != null) {
            avisos.add(aviso);
        }
    }
}
