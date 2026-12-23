package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.fiscal.dto.DfeDocumentoResponse;
import br.com.cactusdigital.erp.fiscal.entity.DfeDocumentoRecebido;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoManifestacaoDfe;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.repository.DfeDocumentoRecebidoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta dos documentos recebidos pela distribuição DF-e. */
@Service
@RequiredArgsConstructor
public class DfeDocumentoService {

    private final DfeDocumentoRecebidoRepository repository;

    @Transactional(readOnly = true)
    public Page<DfeDocumentoResponse> listar(Long empresaId, SituacaoManifestacaoDfe situacao, String busca, Pageable pageable) {
        String termo = busca == null || busca.isBlank() ? null : busca.trim();
        return repository.filtrar(empresaId, situacao, termo, pageable);
    }

    @Transactional(readOnly = true)
    public DfeDocumentoResponse buscarPorId(Long id) {
        DfeDocumentoRecebido d = buscar(id);
        return new DfeDocumentoResponse(d.getId(), d.getEmpresaId(), d.getAmbiente(), d.getChaveAcesso(), d.getNsu(), d.getTipoConteudo(),
                d.getCnpjEmitente(), d.getNomeEmitente(), d.getInscricaoEstadual(), d.getDataEmissao(), d.getValorTotal(), d.getSituacaoNfe(),
                d.getProtocolo(), d.getSituacaoManifestacao(), d.getDataCriacao());
    }

    @Transactional(readOnly = true)
    public String buscarXml(Long id) {
        DfeDocumentoRecebido d = buscar(id);
        if (d.getXml() == null) {
            throw new BusinessException(FiscalErrorCode.XML_NAO_DISPONIVEL, "Documento DF-e #" + id + " sem XML");
        }
        return d.getXml();
    }

    private DfeDocumentoRecebido buscar(Long id) {
        return repository.findById(id).orElseThrow(() -> NotFoundException.of("Documento DF-e", id));
    }
}
