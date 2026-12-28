package br.com.cactusdigital.erp.loja.service;

import br.com.cactusdigital.erp.loja.config.EscopoLoja;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.ModeloEmailRequest;
import br.com.cactusdigital.erp.loja.dto.LojaAdminDto.ModeloEmailResponse;
import br.com.cactusdigital.erp.loja.entity.ModeloEmailLoja;
import br.com.cactusdigital.erp.loja.notificacao.ModeloEmail;
import br.com.cactusdigital.erp.loja.repository.ModeloEmailLojaRepository;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Textos de e-mail editáveis por evento; um registro só existe enquanto a loja personaliza o evento. */
@Service
@RequiredArgsConstructor
public class ModeloEmailLojaService {

    private final ModeloEmailLojaRepository repository;
    private final LojaService lojaService;
    private final EscopoLoja escopo;

    @Transactional(readOnly = true)
    public List<ModeloEmailResponse> listar(Long lojaId) {
        escopo.exigir(lojaId);
        lojaService.buscarEntidade(lojaId);
        var gravados = repository.findByLojaId(lojaId).stream()
                .collect(Collectors.toMap(ModeloEmailLoja::getEvento, Function.identity()));
        return ModeloEmail.padroes().entrySet().stream().map(p -> {
            var g = gravados.get(p.getKey());
            return new ModeloEmailResponse(p.getKey(), g == null ? null : g.getAssunto(), g == null ? null : g.getTexto(),
                    p.getValue().assunto(), p.getValue().texto());
        }).toList();
    }

    /** Só altera os eventos enviados; evento sem modelo editável é ignorado. */
    @Transactional
    public List<ModeloEmailResponse> salvar(Long lojaId, List<ModeloEmailRequest> modelos) {
        escopo.exigir(lojaId);
        lojaService.buscarEntidade(lojaId);
        for (ModeloEmailRequest r : modelos) {
            if (!ModeloEmail.padroes().containsKey(r.evento())) {
                continue;
            }
            String assunto = ConfiguracaoLojaService.limpo(r.assunto());
            String texto = ConfiguracaoLojaService.limpo(r.texto());
            var atual = repository.findByLojaIdAndEvento(lojaId, r.evento());
            if (assunto == null && texto == null) {
                atual.ifPresent(repository::delete);
                continue;
            }
            ModeloEmailLoja m = atual.orElseGet(() -> ModeloEmailLoja.builder().lojaId(lojaId).evento(r.evento()).build());
            m.setAssunto(assunto);
            m.setTexto(texto);
            repository.save(m);
        }
        repository.flush();
        return listar(lojaId);
    }
}
