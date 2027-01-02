package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.exception.ConflictException;
import br.com.cactusdigital.erp.common.exception.NotFoundException;
import br.com.cactusdigital.erp.fiscal.client.CadastroClient;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaConfiguracaoFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.dto.GerarMdfeCargaPropriaRequest;
import br.com.cactusdigital.erp.fiscal.dto.MdfeCabecalhoResponse;
import br.com.cactusdigital.erp.fiscal.dto.NfeDisponivelMdfeResponse;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.MdfeDocumentoVinculado;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaItem;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaXml;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.mapper.FiscalMapper;
import br.com.cactusdigital.erp.fiscal.repository.MdfeCabecalhoRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaXmlRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compõe o MDF-e de carga própria (tpEmit=2) com NF-e autorizadas da própria empresa, sem CT-e. Emissão, encerramento,
 * cancelamento e exclusão são os mesmos de {@link MdfeCabecalhoService}. Só viagem dentro da UF do emitente, e a
 * numeração é reservada depois de todas as validações.
 */
@Service
@RequiredArgsConstructor
public class MdfeCargaPropriaService {

    private static final String CARGA_GERAL = "05";

    private final MdfeCabecalhoRepository repository;
    private final NotaFiscalEletronicaRepository notaRepository;
    private final NotaFiscalEletronicaXmlRepository xmlRepository;
    private final CadastroClient cadastroClient;
    private final FiscalMapper mapper;

    @Transactional(readOnly = true)
    public List<NfeDisponivelMdfeResponse> listarNfesDisponiveis(Long empresaId) {
        return repository.buscarNfesDisponiveis(empresaId);
    }

    @Transactional
    public MdfeCabecalhoResponse gerar(GerarMdfeCargaPropriaRequest request) {
        List<NotaFiscalEletronica> notas = carregarNotas(request);
        EmpresaFiscalDTO emitente = cadastroClient.buscarEmpresa(request.empresaId());
        if (emitente.uf() == null || emitente.codigoIbgeMunicipio() == null) {
            throw new BusinessException(FiscalErrorCode.MDFE_EMITENTE_SEM_ENDERECO);
        }
        Map<Long, DestinoNfeXml> destinos = destinos(notas, emitente);
        BigDecimal peso = request.pesoBrutoKg() != null ? request.pesoBrutoKg() : somarPeso(notas, destinos);

        NotaFiscalEletronicaItem principal = notas.stream().flatMap(n -> n.getItens().stream())
                .max(Comparator.comparing(NotaFiscalEletronicaItem::getValorTotal))
                .orElseThrow(() -> new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS, "NF-e sem itens"));
        GerarMdfeCargaPropriaRequest.Produto produto = request.produto();
        String tipoCarga = produto != null && produto.tipoCarga() != null ? produto.tipoCarga() : CARGA_GERAL;
        String descricao = produto != null && temTexto(produto.descricao()) ? produto.descricao() : principal.getDescricao();
        String ncm = produto != null && produto.ncm() != null ? produto.ncm() : ncmValido(principal.getNcm());

        // Uma única NF-e é carga lotação (infLotacao): CEPs e NCM.
        boolean lotacao = notas.size() == 1;
        String cepCarregamento = null;
        String cepDescarga = null;
        if (lotacao) {
            cepCarregamento = digitos(emitente.cep());
            cepDescarga = digitos(destinos.get(notas.get(0).getId()).cep());
            String falta = ncm == null ? "NCM do produto predominante"
                    : cepCarregamento == null || cepCarregamento.length() != 8 ? "CEP do emitente"
                    : cepDescarga == null || cepDescarga.length() != 8 ? "CEP do destinatário" : null;
            if (falta != null) {
                throw new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS,
                        "MDF-e com uma única NF-e é carga lotação: falta " + falta);
            }
        }

        EmpresaConfiguracaoFiscalDTO configuracao = cadastroClient.buscarConfiguracaoFiscal(request.empresaId());
        AmbienteFiscal ambiente = "PRODUCAO".equalsIgnoreCase(configuracao.ambienteFiscal())
                ? AmbienteFiscal.PRODUCAO : AmbienteFiscal.HOMOLOGACAO;
        notas.stream().filter(n -> n.getAmbiente() != ambiente).findFirst().ifPresent(n -> {
            throw new BusinessException(FiscalErrorCode.MDFE_NFE_AMBIENTE_DIFERENTE,
                    "NF-e #" + n.getId() + " é de " + n.getAmbiente() + " e a empresa está em " + ambiente);
        });
        EmpresaConfiguracaoFiscalDTO numeracao = cadastroClient.reservarProximoNumeroMdfe(request.empresaId());

        MdfeCabecalho mdfe = MdfeCabecalho.builder()
                .empresaId(request.empresaId())
                .tipoEmitente(MdfeCabecalho.CARGA_PROPRIA)
                .serie(numeracao.serieMdfe())
                .numero(numeracao.proximoNumeroMdfe())
                .ambiente(ambiente)
                .uf(emitente.uf())
                .rntrc(request.rntrc())
                .tipoCarga(tipoCarga)
                .produtoPredominante(descricao.strip())
                .produtoNcm(ncm)
                .cepCarregamento(cepCarregamento)
                .cepDescarga(cepDescarga)
                .veiculoPlaca(request.veiculoPlaca())
                .veiculoUf(request.veiculoUf() != null ? request.veiculoUf() : emitente.uf())
                .veiculoRenavam(request.veiculoRenavam())
                .veiculoTaraKg(request.veiculoTaraKg())
                .veiculoCapacidadeKg(request.veiculoCapacidadeKg())
                .tipoRodado(request.tipoRodado() != null ? request.tipoRodado() : "06")
                .tipoCarroceria(request.tipoCarroceria() != null ? request.tipoCarroceria() : "02")
                .condutorNome(request.condutorNome().strip())
                .condutorCpf(request.condutorCpf())
                .municipioCarregamentoCodigoIbge(emitente.codigoIbgeMunicipio())
                .municipioCarregamentoNome(emitente.municipio())
                .dataInicioViagem(request.dataInicioViagem() != null ? request.dataInicioViagem() : LocalDate.now())
                .valorTotalCarga(notas.stream().map(NotaFiscalEletronica::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add))
                .pesoBrutoTotal(peso)
                .situacao(SituacaoNotaFiscal.RASCUNHO)
                .build();

        for (NotaFiscalEletronica nota : notas) {
            DestinoNfeXml destino = destinos.get(nota.getId());
            mdfe.getDocumentos().add(MdfeDocumentoVinculado.builder()
                    .mdfeCabecalho(mdfe)
                    .notaFiscal(nota)
                    .municipioDescargaCodigoIbge(destino.codigoIbgeMunicipio())
                    .municipioDescargaNome(destino.municipio())
                    .build());
        }
        return mapper.toResponse(repository.save(mdfe));
    }

    /** NF-e na ordem do pedido, travadas contra cancelamento ou outro manifesto simultâneo. */
    private List<NotaFiscalEletronica> carregarNotas(GerarMdfeCargaPropriaRequest request) {
        if (new HashSet<>(request.nfeIds()).size() != request.nfeIds().size()) {
            throw new BusinessException(FiscalErrorCode.MDFE_NFE_DUPLICADA_NA_REQUISICAO);
        }
        request.nfeIds().stream().sorted().forEach(notaRepository::buscarParaAtualizar);
        Map<Long, NotaFiscalEletronica> porId = new LinkedHashMap<>();
        notaRepository.buscarComItens(request.nfeIds()).forEach(n -> porId.put(n.getId(), n));
        List<NotaFiscalEletronica> notas = request.nfeIds().stream().map(id -> {
            NotaFiscalEletronica nota = porId.get(id);
            if (nota == null) {
                throw NotFoundException.of("NF-e", id);
            }
            return nota;
        }).toList();
        for (NotaFiscalEletronica nota : notas) {
            Transmissoes.exigirLivre(nota); // cancelamento em andamento
            if (!Objects.equals(nota.getEmpresaId(), request.empresaId())) {
                throw new BusinessException(FiscalErrorCode.MDFE_NFE_DE_OUTRA_EMPRESA, "NF-e #" + nota.getId() + " é de outra empresa");
            }
            if (nota.getSituacao() != SituacaoNotaFiscal.AUTORIZADA) {
                throw new BusinessException(FiscalErrorCode.MDFE_NFE_NAO_AUTORIZADA,
                        "NF-e #" + nota.getId() + " está " + nota.getSituacao() + " — precisa estar AUTORIZADA");
            }
            if (nota.getNotaOrigemId() != null) {
                throw new BusinessException(FiscalErrorCode.MDFE_NFE_NAO_AUTORIZADA,
                        "NF-e #" + nota.getId() + " é de devolução, não suportada no MDF-e");
            }
        }
        List<Long> jaVinculadas = repository.buscarNfeIdsJaVinculados(request.nfeIds());
        if (!jaVinculadas.isEmpty()) {
            throw new ConflictException(FiscalErrorCode.MDFE_NFE_JA_VINCULADA, "NF-e já em outro MDF-e: " + jaVinculadas);
        }
        return notas;
    }

    private Map<Long, DestinoNfeXml> destinos(List<NotaFiscalEletronica> notas, EmpresaFiscalDTO emitente) {
        Map<Long, DestinoNfeXml> destinos = new LinkedHashMap<>();
        for (NotaFiscalEletronica nota : notas) {
            DestinoNfeXml destino = DestinoNfeXml.ler(xmlRepository.findById(nota.getId())
                    .map(NotaFiscalEletronicaXml::getXmlProcessado).orElse(null));
            if (destino.codigoIbgeMunicipio() == null || destino.municipio() == null) {
                throw new BusinessException(FiscalErrorCode.MDFE_DESTINATARIO_SEM_ENDERECO,
                        "NF-e #" + nota.getId() + " sem XML autorizado com o município do destinatário");
            }
            if (!Objects.equals(destino.uf(), emitente.uf())) {
                throw new BusinessException(FiscalErrorCode.MDFE_VIAGEM_INTERESTADUAL_NAO_SUPORTADA,
                        "NF-e #" + nota.getId() + " tem destino em " + destino.uf() + ", emitente em " + emitente.uf());
            }
            destinos.put(nota.getId(), destino);
        }
        return destinos;
    }

    private static BigDecimal somarPeso(List<NotaFiscalEletronica> notas, Map<Long, DestinoNfeXml> destinos) {
        BigDecimal total = BigDecimal.ZERO;
        for (NotaFiscalEletronica nota : notas) {
            BigDecimal peso = destinos.get(nota.getId()).pesoBruto() != null
                    ? destinos.get(nota.getId()).pesoBruto() : nota.getPesoBruto();
            if (peso == null || peso.signum() <= 0) {
                throw new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS,
                        "NF-e #" + nota.getId() + " sem peso bruto: informe o peso total da carga");
            }
            total = total.add(peso);
        }
        return total;
    }

    private static String ncmValido(String ncm) {
        return ncm != null && ncm.matches("\\d{8}") ? ncm : null;
    }

    private static String digitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }

    private static boolean temTexto(String valor) {
        return valor != null && !valor.isBlank();
    }
}
