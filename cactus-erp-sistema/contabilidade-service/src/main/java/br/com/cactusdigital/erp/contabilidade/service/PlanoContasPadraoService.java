package br.com.cactusdigital.erp.contabilidade.service;

import br.com.cactusdigital.erp.contabilidade.dto.AplicacaoPlanoPadraoResponse;
import br.com.cactusdigital.erp.contabilidade.dto.PlanoContaRequest;
import br.com.cactusdigital.erp.contabilidade.dto.RegraContabilizacaoRequest;
import br.com.cactusdigital.erp.contabilidade.dto.RegraPartidaRequest;
import br.com.cactusdigital.erp.contabilidade.entity.PlanoConta;
import br.com.cactusdigital.erp.contabilidade.repository.PlanoContaRepository;
import br.com.cactusdigital.erp.contabilidade.repository.RegraContabilizacaoRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aplica o {@link PlanoContasPadrao} a uma empresa. Nunca altera o que já existe: conta com o mesmo código e outro
 * nome/tipo vira aviso (e as regras que dependem dela não são criadas), regra já cadastrada fica. Reaplicar é seguro.
 */
@Service
@RequiredArgsConstructor
public class PlanoContasPadraoService {

    private final PlanoContaRepository planoRepository;
    private final RegraContabilizacaoRepository regraRepository;
    private final PlanoContaService planoContaService;
    private final RegraContabilizacaoService regraService;

    @Transactional
    public AplicacaoPlanoPadraoResponse aplicar(Long empresaId) {
        Map<String, PlanoConta> existentes = new HashMap<>();
        planoRepository.findByEmpresaIdOrderByCodigoAsc(empresaId).forEach(c -> existentes.put(c.getCodigo(), c));

        Map<String, Long> ids = new HashMap<>();
        List<String> avisos = new ArrayList<>();
        int criadas = 0;
        int mantidas = 0;
        for (PlanoContasPadrao.Conta modelo : PlanoContasPadrao.contas()) {
            PlanoConta atual = existentes.get(modelo.codigo());
            if (atual != null) {
                if (atual.getNome().equalsIgnoreCase(modelo.nome()) && atual.getTipo() == modelo.tipo()
                        && atual.isContaAnalitica() == modelo.analitica()) {
                    ids.put(modelo.codigo(), atual.getId());
                    mantidas++;
                } else {
                    avisos.add("Conta %s já existe como \"%s\" (o modelo traz \"%s\"): mantida"
                            .formatted(modelo.codigo(), atual.getNome(), modelo.nome()));
                }
                continue;
            }
            Long paiId = modelo.codigoPai() == null ? null : ids.get(modelo.codigoPai());
            if (modelo.codigoPai() != null && paiId == null) {
                avisos.add("Conta %s (%s) não criada: a conta pai %s é diferente do modelo"
                        .formatted(modelo.codigo(), modelo.nome(), modelo.codigoPai()));
                continue;
            }
            ids.put(modelo.codigo(), planoContaService.criar(new PlanoContaRequest(empresaId, modelo.codigo(),
                    modelo.nome(), paiId, modelo.tipo(), modelo.natureza(), modelo.analitica(), null, null)).id());
            criadas++;
        }

        int regrasCriadas = 0;
        int regrasMantidas = 0;
        for (PlanoContasPadrao.Regra regra : PlanoContasPadrao.regras()) {
            if (regraRepository.existsByEmpresaIdAndEvento(empresaId, regra.evento())) {
                regrasMantidas++;
                continue;
            }
            if (!regra.partidas().stream().allMatch(p -> ids.containsKey(p.conta()))) {
                avisos.add("Regra do evento " + regra.evento() + " não criada: falta conta do modelo");
                continue;
            }
            List<RegraPartidaRequest> partidas = regra.partidas().stream()
                    .map(p -> new RegraPartidaRequest(p.tipo(), ids.get(p.conta()), null, p.base(), null))
                    .toList();
            regraService.criar(new RegraContabilizacaoRequest(empresaId, regra.evento(), regra.descricao(), null, null,
                    null, regra.historico(), null, partidas));
            regrasCriadas++;
        }
        return new AplicacaoPlanoPadraoResponse(criadas, mantidas, regrasCriadas, regrasMantidas, avisos);
    }
}
