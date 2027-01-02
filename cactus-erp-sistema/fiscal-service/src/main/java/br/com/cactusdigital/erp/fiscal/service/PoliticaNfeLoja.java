package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.dto.DocumentoVendaOnlineDto;
import br.com.cactusdigital.erp.fiscal.entity.DocumentoVendaOnline;
import br.com.cactusdigital.erp.fiscal.entity.ModeloVendaOnline;
import br.com.cactusdigital.erp.fiscal.repository.DocumentoVendaOnlineRepository;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Qual documento a venda online emite. Interestadual é sempre NF-e 55 (a NFC-e só admite operação interna). Dentro
 * da UF vale a preferência mais específica (loja+UF, loja, empresa+UF, empresa) e, sem nenhuma, a NFC-e 65.
 */
@Component
@RequiredArgsConstructor
public class PoliticaNfeLoja {

    private static final long TODAS_AS_LOJAS = 0L;
    private static final String QUALQUER_UF = "";

    private final DocumentoVendaOnlineRepository repository;

    public ModeloVendaOnline modelo(Long empresaId, Long lojaId, String ufEmitente, String ufDestino) {
        if (ufDestino != null && ufEmitente != null && !ufDestino.equalsIgnoreCase(ufEmitente)) {
            return ModeloVendaOnline.NFE;
        }
        String uf = ufDestino == null ? QUALQUER_UF : ufDestino.toUpperCase(Locale.ROOT);
        List<DocumentoVendaOnline> regras = repository.findByEmpresaIdOrderByLojaIdAscUfDestinoAsc(empresaId);
        for (long loja : new long[] {lojaId == null ? TODAS_AS_LOJAS : lojaId, TODAS_AS_LOJAS}) {
            for (String destino : new String[] {uf, QUALQUER_UF}) {
                for (DocumentoVendaOnline regra : regras) {
                    if (regra.getLojaId() == loja && regra.getUfDestino().equals(destino)) {
                        return regra.getModelo();
                    }
                }
            }
        }
        return ModeloVendaOnline.NFCE;
    }

    @Transactional(readOnly = true)
    public List<DocumentoVendaOnlineDto> listar(Long empresaId) {
        return repository.findByEmpresaIdOrderByLojaIdAscUfDestinoAsc(empresaId).stream().map(PoliticaNfeLoja::dto).toList();
    }

    /** Cria ou troca a preferência daquela empresa/loja/UF. */
    @Transactional
    public DocumentoVendaOnlineDto salvar(DocumentoVendaOnlineDto pedido) {
        Long loja = pedido.lojaId() == null ? TODAS_AS_LOJAS : pedido.lojaId();
        String uf = pedido.ufDestino() == null ? QUALQUER_UF : pedido.ufDestino().toUpperCase(Locale.ROOT);
        DocumentoVendaOnline regra = repository.findByEmpresaIdAndLojaIdAndUfDestino(pedido.empresaId(), loja, uf)
                .orElseGet(() -> DocumentoVendaOnline.builder().empresaId(pedido.empresaId()).lojaId(loja).ufDestino(uf).build());
        regra.setModelo(pedido.modelo());
        return dto(repository.save(regra));
    }

    private static DocumentoVendaOnlineDto dto(DocumentoVendaOnline r) {
        return new DocumentoVendaOnlineDto(r.getEmpresaId(), r.getLojaId() == TODAS_AS_LOJAS ? null : r.getLojaId(),
                r.getUfDestino().isEmpty() ? null : r.getUfDestino(), r.getModelo());
    }
}
