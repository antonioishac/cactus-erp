package br.com.cactusdigital.erp.agentes.byok;

import br.com.cactusdigital.erp.agentes.entity.AgenteCredencial;
import br.com.cactusdigital.erp.agentes.repository.AgenteCredencialRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Rotação da chave mestra: com {@code chave-mestra-anterior} configurada, recifra na subida todas as credenciais com a
 * chave atual (idempotente). Uma credencial que não abre com nenhuma das duas é só registrada no log.
 */
@Component
@RequiredArgsConstructor
public class RotacaoChaveMestra implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(RotacaoChaveMestra.class);

    private final CifradorChave cifrador;
    private final AgenteCredencialRepository credenciais;

    @Override
    public void run(ApplicationArguments args) {
        if (cifrador.emRotacao()) {
            recifrarTodas();
        }
    }

    /** @return quantas credenciais não abriram (0 = a chave anterior já pode ser removida). */
    public int recifrarTodas() {
        int recifradas = 0;
        int falhas = 0;
        for (AgenteCredencial c : credenciais.findAll()) {
            try {
                var novo = cifrador.recifrar(c.getEmpresaId(), c.getChaveCifrada());
                if (novo.isPresent()) {
                    c.setChaveCifrada(novo.get());
                    credenciais.save(c);
                    recifradas++;
                }
            } catch (RuntimeException e) {
                falhas++;
                log.error("Rotação da chave mestra: credencial da empresa {} não foi recifrada ({})", c.getEmpresaId(),
                        e.getClass().getSimpleName());
            }
        }
        log.info("Rotação da chave mestra: {} credencial(is) recifrada(s), {} falha(s)", recifradas, falhas);
        return falhas;
    }
}
