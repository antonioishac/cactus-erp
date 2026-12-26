package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.mobile.config.EscopoUsuario;
import br.com.cactusdigital.erp.mobile.dto.PreferenciaPush;
import br.com.cactusdigital.erp.mobile.entity.PushPreferencia;
import br.com.cactusdigital.erp.mobile.repository.PushPreferenciaRepository;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Preferências do usuário logado na empresa ativa. */
@Service
public class PushPreferenciaService {

    private final PushPreferenciaRepository preferencias;
    private final EscopoUsuario escopo;

    public PushPreferenciaService(PushPreferenciaRepository preferencias, EscopoUsuario escopo) {
        this.preferencias = preferencias;
        this.escopo = escopo;
    }

    @Transactional(readOnly = true)
    public PreferenciaPush consultar() {
        return preferencias.findByEmpresaIdAndUsuarioId(escopo.empresaId(), escopo.usuarioId())
                .map(p -> new PreferenciaPush(p.categoriasDesligadas(), p.getSilencioInicio(), p.getSilencioFim(), p.getAgruparMinutos()))
                .orElseGet(() -> new PreferenciaPush(Set.of(), null, null, 0));
    }

    @Transactional
    public void salvar(PreferenciaPush pedido) {
        Long empresaId = escopo.empresaId();
        Long usuarioId = escopo.usuarioId();
        PushPreferencia p = preferencias.findByEmpresaIdAndUsuarioId(empresaId, usuarioId)
                .orElseGet(() -> PushPreferencia.builder().empresaId(empresaId).usuarioId(usuarioId).build());
        p.setDesligadas(pedido.desligadas().stream().map(Enum::name).sorted().collect(Collectors.joining(",")));
        p.setSilencioInicio(pedido.silencioInicio());
        p.setSilencioFim(pedido.silencioFim());
        p.setAgruparMinutos(pedido.agruparMinutos());
        preferencias.save(p);
    }
}
