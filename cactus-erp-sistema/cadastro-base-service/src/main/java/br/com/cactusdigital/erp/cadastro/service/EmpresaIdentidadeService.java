package br.com.cactusdigital.erp.cadastro.service;

import br.com.cactusdigital.erp.cadastro.dto.EmpresaIdentidadeResponse;
import br.com.cactusdigital.erp.cadastro.entity.Empresa;
import br.com.cactusdigital.erp.cadastro.entity.EmpresaLogo;
import br.com.cactusdigital.erp.cadastro.repository.EmpresaLogoRepository;
import br.com.cactusdigital.erp.cadastro.repository.EmpresaRepository;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Logo e identidade da empresa para os relatórios. Valida o arquivo pelo conteúdo, não pela extensão enviada. */
@Service
@RequiredArgsConstructor
public class EmpresaIdentidadeService {

    static final int TAMANHO_MAXIMO = 1_048_576;

    private final EmpresaRepository empresaRepository;
    private final EmpresaLogoRepository logoRepository;

    @Transactional
    public void salvarLogo(Long empresaId, byte[] bytes) {
        empresaRepository.findById(empresaId).orElseThrow(() -> NotFoundException.of("Empresa", empresaId));
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Arquivo do logo vazio.");
        }
        if (bytes.length > TAMANHO_MAXIMO) {
            throw new IllegalArgumentException("O logo deve ter no máximo 1 MB.");
        }
        String tipo = tipoPeloConteudo(bytes);
        if (tipo == null) {
            throw new IllegalArgumentException("O logo deve ser uma imagem PNG ou JPEG.");
        }
        EmpresaLogo logo = logoRepository.findById(empresaId).orElseGet(() -> new EmpresaLogo(empresaId, tipo, bytes, Instant.now()));
        logo.setContentType(tipo);
        logo.setConteudo(bytes);
        logo.setAtualizadoEm(Instant.now());
        logoRepository.save(logo);
    }

    @Transactional
    public void removerLogo(Long empresaId) {
        logoRepository.findById(empresaId).ifPresent(logoRepository::delete);
    }

    @Transactional(readOnly = true)
    public Optional<EmpresaLogo> logo(Long empresaId) {
        return logoRepository.findById(empresaId);
    }

    @Transactional(readOnly = true)
    public EmpresaIdentidadeResponse identidade(Long empresaId) {
        Empresa e = empresaRepository.findById(empresaId).orElseThrow(() -> NotFoundException.of("Empresa", empresaId));
        Optional<EmpresaLogo> logo = logoRepository.findById(empresaId);
        return new EmpresaIdentidadeResponse(e.getRazaoSocial(), e.getNomeFantasia(), e.getCnpj(), e.getInscricaoEstadual(),
                endereco(e), e.getTelefone(), e.getEmail(), e.getSite(),
                logo.map(l -> Base64.getEncoder().encodeToString(l.getConteudo())).orElse(null),
                logo.map(EmpresaLogo::getContentType).orElse(null));
    }

    static String tipoPeloConteudo(byte[] b) {
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
            return "image/png";
        }
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        return null;
    }

    private static String endereco(Empresa e) {
        String rua = Stream.of(e.getLogradouro(), e.getNumero(), e.getComplemento())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(", "));
        String cidade = Stream.of(e.getMunicipio(), e.getUf())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining("/"));
        return Stream.of(rua, e.getBairro(), cidade, e.getCep() == null || e.getCep().isBlank() ? null : "CEP " + e.getCep())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" - "));
    }
}
