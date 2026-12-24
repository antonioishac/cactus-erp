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
 * Matéria-prima → produto em processo (consumo) → acabado (entrada). As contas vêm das regras de contabilização da
 * empresa; sem regra nada é lançado. Chamado depois do commit do estoque e seguro de repetir.
 */
@Component
@RequiredArgsConstructor
public class ContabilizacaoProducao {

    static final String CONSUMO = "PRODUCAO_CONSUMO";
    static final String ENTRADA = "PRODUCAO_ENTRADA";

    private final Contabilidade contabilidade;

    /** Retrato do apontamento, lido dentro da transação. */
    record Fato(Long empresaId, Long apontamentoId, Long ordemId, SituacaoApontamento situacao, BigDecimal custo,
            boolean custoCompleto, boolean temAcabado, LocalDate data) {

        static Fato de(Apontamento a) {
            LocalDate data = a.getDataCriacao().atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate();
            return new Fato(a.getOrdem().getEmpresaId(), a.getId(), a.getOrdem().getId(), a.getSituacao(),
                    a.getCustoMaterial().setScale(2, RoundingMode.HALF_UP), a.isCustoCompleto(),
                    a.getQuantidadeBoa().signum() > 0, data);
        }
    }

    /** @return o aviso a gravar no apontamento ({@code null} quando está tudo lançado). */
    String sincronizar(Fato fato) {
        List<String> avisos = new ArrayList<>();
        if (fato.situacao() == SituacaoApontamento.ESTORNADO) {
            adicionar(avisos, contabilidade.estornar(fato.empresaId(), ENTRADA, fato.apontamentoId()));
            adicionar(avisos, contabilidade.estornar(fato.empresaId(), CONSUMO, fato.apontamentoId()));
        } else if (fato.custo().signum() <= 0) {
            avisos.add("Não contabilizado: consumo sem custo");
        } else {
            adicionar(avisos, lancar(fato, CONSUMO));
            // só refugo: o material fica em produto em processo
            if (fato.temAcabado()) {
                adicionar(avisos, lancar(fato, ENTRADA));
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

    private String lancar(Fato fato, String evento) {
        return contabilidade.contabilizar(new Contabilidade.Evento(fato.empresaId(), evento, fato.apontamentoId(),
                fato.custo(), fato.data(), "OP-" + fato.ordemId()));
    }

    private static void adicionar(List<String> avisos, String aviso) {
        if (aviso != null) {
            avisos.add(aviso);
        }
    }
}
