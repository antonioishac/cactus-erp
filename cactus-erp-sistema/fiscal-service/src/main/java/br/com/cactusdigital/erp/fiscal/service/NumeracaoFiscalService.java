package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.fiscal.dto.NumeracaoSerieResponse;
import br.com.cactusdigital.erp.fiscal.dto.NumeracaoSerieResponse.Faixa;
import br.com.cactusdigital.erp.fiscal.dto.NumeracaoSerieResponse.NumeroPendente;
import br.com.cactusdigital.erp.fiscal.dto.NumeroUsado;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoInutilizacao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.repository.InutilizacaoNumeracaoNfeRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalConsumidorRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conferência da numeração de NF-e/NFC-e emitidas pelo ERP: números pulados (sem nota e sem inutilização homologada) e
 * números parados em rascunho, erro ou rejeição. Só consulta; quem inutiliza é o usuário, na tela própria.
 */
@Service
@RequiredArgsConstructor
public class NumeracaoFiscalService {

    private static final EnumSet<SituacaoNotaFiscal> PENDENTES = EnumSet.of(SituacaoNotaFiscal.RASCUNHO,
            SituacaoNotaFiscal.ENVIADA, SituacaoNotaFiscal.ERRO, SituacaoNotaFiscal.REJEITADA);

    private final NotaFiscalEletronicaRepository nfeRepository;
    private final NotaFiscalConsumidorRepository nfceRepository;
    private final InutilizacaoNumeracaoNfeRepository inutilizacaoRepository;

    @Transactional(readOnly = true)
    public List<NumeracaoSerieResponse> conferir(Long empresaId) {
        EscopoEmpresa.exigir(empresaId);
        List<NumeroUsado> usados = Stream.concat(nfeRepository.numerosUsados(empresaId).stream(),
                nfceRepository.numerosUsados(empresaId).stream()).toList();
        List<Inutilizada> inutilizadas = inutilizacaoRepository
                .findByEmpresaIdAndSituacao(empresaId, SituacaoInutilizacao.HOMOLOGADA).stream()
                .map(i -> new Inutilizada(i.getModelo(), i.getSerie(), i.getNumeroInicial(), i.getNumeroFinal()))
                .toList();
        return calcular(usados, inutilizadas);
    }

    record Inutilizada(String modelo, String serie, long inicial, long ultimo) {
    }

    static List<NumeracaoSerieResponse> calcular(List<NumeroUsado> usados, List<Inutilizada> inutilizadas) {
        Map<String, List<NumeroUsado>> porSerie = new TreeMap<>();
        usados.stream().filter(u -> u.numero() != null && u.serie() != null)
                .forEach(u -> porSerie.computeIfAbsent(u.modelo() + "/" + u.serie(), k -> new ArrayList<>()).add(u));
        return porSerie.values().stream().map(notas -> serie(notas, inutilizadas)).toList();
    }

    private static NumeracaoSerieResponse serie(List<NumeroUsado> notas, List<Inutilizada> inutilizadas) {
        String modelo = notas.getFirst().modelo();
        String serie = notas.getFirst().serie();
        long primeiro = notas.stream().mapToLong(NumeroUsado::numero).min().orElseThrow();
        long ultimo = notas.stream().mapToLong(NumeroUsado::numero).max().orElseThrow();

        List<Faixa> ocupadas = new ArrayList<>();
        notas.forEach(n -> ocupadas.add(new Faixa(n.numero(), n.numero())));
        inutilizadas.stream().filter(i -> i.modelo().equals(modelo) && i.serie().equals(serie))
                .forEach(i -> ocupadas.add(new Faixa(i.inicial(), i.ultimo())));
        ocupadas.sort(Comparator.comparingLong(Faixa::inicial));
        List<Faixa> buracos = new ArrayList<>();
        long proximo = primeiro;
        for (Faixa faixa : ocupadas) {
            if (faixa.inicial() > proximo && proximo <= ultimo) {
                buracos.add(new Faixa(proximo, Math.min(faixa.inicial() - 1, ultimo)));
            }
            proximo = Math.max(proximo, faixa.ultimo() + 1);
        }

        // Número reaproveitado por uma nota que seguiu adiante não está pendente
        var resolvidos = notas.stream().filter(n -> !PENDENTES.contains(n.situacao())).map(NumeroUsado::numero)
                .collect(java.util.stream.Collectors.toSet());
        List<NumeroPendente> pendentes = notas.stream()
                .filter(n -> PENDENTES.contains(n.situacao()) && !resolvidos.contains(n.numero()))
                .sorted(Comparator.comparing(NumeroUsado::numero))
                .map(n -> new NumeroPendente(n.numero(), n.situacao(), n.notaId()))
                .toList();
        return new NumeracaoSerieResponse(modelo, serie, primeiro, ultimo, buracos, pendentes);
    }
}
