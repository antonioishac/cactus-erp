package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.EntregaDto;
import br.com.cactusdigital.erp.loja.entity.BairroEntrega;
import br.com.cactusdigital.erp.loja.entity.EntregaLoja;
import br.com.cactusdigital.erp.loja.repository.EntregaLojaRepository;
import br.com.cactusdigital.erp.loja.repository.LojaRepository;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Pedido mínimo, tempos estimados e taxa por bairro. Sem configuração, tudo fica como antes. */
@Service
@RequiredArgsConstructor
public class EntregaService {

    private final EntregaLojaRepository repository;
    private final LojaRepository lojaRepository;
    private final EscopoLoja escopo;

    /** Leitura sem escopo de usuário: usada pela vitrine e pelo checkout. */
    @Transactional(readOnly = true)
    public EntregaDto da(Long lojaId) {
        return repository.findByLojaId(lojaId).map(EntregaService::dto)
                .orElseGet(() -> new EntregaDto(null, null, null, false, List.of()));
    }

    @Transactional(readOnly = true)
    public EntregaDto consultar(Long lojaId) {
        exigirLoja(lojaId);
        return da(lojaId);
    }

    @Transactional
    public EntregaDto salvar(Long lojaId, EntregaDto request) {
        exigirLoja(lojaId);
        EntregaLoja e = repository.findByLojaId(lojaId).orElseGet(() -> EntregaLoja.builder().lojaId(lojaId).build());
        e.setPedidoMinimo(request.pedidoMinimo());
        e.setTempoEntregaMin(request.tempoEntregaMin());
        e.setTempoRetiradaMin(request.tempoRetiradaMin());
        e.setSomenteBairro(request.somenteBairro());
        e.setBairros(request.bairros() == null ? new ArrayList<>() : new ArrayList<>(request.bairros()));
        return dto(repository.save(e));
    }

    /** Compara sem acento, caixa e espaços repetidos. */
    static Optional<BairroEntrega> bairro(List<BairroEntrega> bairros, String nome) {
        String procurado = chave(nome);
        return procurado.isEmpty() ? Optional.empty()
                : bairros.stream().filter(b -> chave(b.bairro()).equals(procurado)).findFirst();
    }

    private static String chave(String nome) {
        return nome == null ? "" : Normalizer.normalize(nome, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static EntregaDto dto(EntregaLoja e) {
        return new EntregaDto(e.getPedidoMinimo(), e.getTempoEntregaMin(), e.getTempoRetiradaMin(), e.isSomenteBairro(), e.getBairros());
    }

    private void exigirLoja(Long lojaId) {
        if (!lojaRepository.existsById(lojaId)) {
            throw NotFoundException.of("Loja", lojaId);
        }
        escopo.exigir(lojaId);
    }
}
