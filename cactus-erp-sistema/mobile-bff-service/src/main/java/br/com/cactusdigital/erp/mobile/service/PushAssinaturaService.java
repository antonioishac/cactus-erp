package br.com.cactusdigital.erp.mobile.service;

import br.com.cactusdigital.erp.mobile.config.EscopoUsuario;
import br.com.cactusdigital.erp.mobile.dto.AssinaturaPushRequest;
import br.com.cactusdigital.erp.mobile.entity.PushAssinatura;
import br.com.cactusdigital.erp.mobile.repository.PushAssinaturaRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PushAssinaturaService {

    private final PushAssinaturaRepository assinaturas;
    private final EscopoUsuario escopo;

    public PushAssinaturaService(PushAssinaturaRepository assinaturas, EscopoUsuario escopo) {
        this.assinaturas = assinaturas;
        this.escopo = escopo;
    }

    /** Cadastra o aparelho; se o mesmo endpoint já existia (outro usuário/empresa no mesmo navegador), passa para o atual. */
    @Transactional
    public void assinar(AssinaturaPushRequest pedido) {
        String hash = hash(pedido.endpoint());
        PushAssinatura a = assinaturas.findByEndpointHash(hash).orElseGet(() -> PushAssinatura.builder().endpointHash(hash).build());
        a.setEmpresaId(escopo.empresaId());
        a.setUsuarioId(escopo.usuarioId());
        a.setEndpoint(pedido.endpoint());
        a.setChaveP256dh(pedido.keys().p256dh());
        a.setSegredoAuth(pedido.keys().auth());
        assinaturas.save(a);
    }

    @Transactional
    public void cancelar(String endpoint) {
        assinaturas.deleteByEndpointHashAndUsuarioId(hash(endpoint), escopo.usuarioId());
    }

    public static String hash(String endpoint) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
