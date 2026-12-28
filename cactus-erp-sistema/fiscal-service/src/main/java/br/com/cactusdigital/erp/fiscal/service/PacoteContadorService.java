package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.common.security.EscopoEmpresa;
import br.com.cactusdigital.erp.fiscal.entity.InutilizacaoNumeracaoNfe;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronica;
import br.com.cactusdigital.erp.fiscal.entity.NotaFiscalEletronicaXml;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoInutilizacao;
import br.com.cactusdigital.erp.fiscal.entity.SituacaoNotaFiscal;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import br.com.cactusdigital.erp.fiscal.repository.InutilizacaoNumeracaoNfeRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalConsumidorRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaRepository;
import br.com.cactusdigital.erp.fiscal.repository.NotaFiscalEletronicaXmlRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * ZIP para o contador: XML autorizados/denegados e de cancelamento das NF-e, XML de inutilização, DANFE (opcional) e um
 * índice CSV de todas as NF-e e NFC-e. Só lê o que já está guardado; nada é transmitido.
 */
@Service
@RequiredArgsConstructor
public class PacoteContadorService {

    static final int MAXIMO_DIAS = 366;
    static final int MAXIMO_NOTAS = 5000;
    static final int MAXIMO_DANFE = 500;
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(FUSO);

    private final NotaFiscalEletronicaRepository nfeRepository;
    private final NotaFiscalEletronicaXmlRepository xmlRepository;
    private final NotaFiscalConsumidorRepository nfceRepository;
    private final InutilizacaoNumeracaoNfeRepository inutilizacaoRepository;
    private final DanfeNfeService danfeService;

    @Transactional(readOnly = true)
    public byte[] gerar(Long empresaId, LocalDate dataInicio, LocalDate dataFim, boolean comDanfe) {
        EscopoEmpresa.exigir(empresaId);
        if (dataFim.isBefore(dataInicio) || ChronoUnit.DAYS.between(dataInicio, dataFim) >= MAXIMO_DIAS) {
            throw invalido("Informe um período de até um ano");
        }
        Instant inicio = dataInicio.atStartOfDay(FUSO).toInstant();
        Instant fim = dataFim.plusDays(1).atStartOfDay(FUSO).toInstant();
        List<NotaFiscalEletronica> notas = nfeRepository.buscarDoContador(empresaId, inicio, fim);
        var nfces = nfceRepository.buscarDoContador(empresaId, inicio, fim);
        if (notas.size() + nfces.size() > MAXIMO_NOTAS) {
            throw invalido("Mais de " + MAXIMO_NOTAS + " notas no período: reduza o intervalo");
        }
        var imprimiveis = EnumSet.of(SituacaoNotaFiscal.AUTORIZADA, SituacaoNotaFiscal.CANCELADA);
        if (comDanfe && notas.stream().filter(n -> imprimiveis.contains(n.getSituacao())).count() > MAXIMO_DANFE) {
            throw invalido("Mais de " + MAXIMO_DANFE + " DANFE no período: desmarque o DANFE ou reduza o intervalo");
        }
        Map<Long, NotaFiscalEletronicaXml> xmls = xmlRepository
                .findAllById(notas.stream().map(NotaFiscalEletronica::getId).toList())
                .stream().collect(Collectors.toMap(NotaFiscalEletronicaXml::getNotaFiscalId, Function.identity()));

        var saida = new ByteArrayOutputStream();
        var indice = new StringBuilder("﻿modelo;serie;numero;emissao;situacao;valor;chave;protocolo;xml\r\n");
        try (var zip = new ZipOutputStream(saida)) {
            for (NotaFiscalEletronica nota : notas) {
                String nome = nota.getChaveAcesso() != null ? nota.getChaveAcesso() : "nota-" + nota.getId();
                NotaFiscalEletronicaXml xml = xmls.get(nota.getId());
                if (xml != null) {
                    incluir(zip, "nfe/" + nome + "-procNFe.xml", bytes(xml.getXmlProcessado()));
                    if (xml.getXmlCancelamento() != null) {
                        incluir(zip, "nfe/" + nome + "-cancelamento.xml", bytes(xml.getXmlCancelamento()));
                    }
                }
                if (comDanfe && imprimiveis.contains(nota.getSituacao())) {
                    incluir(zip, "danfe/" + nome + ".pdf", danfeService.gerar(nota.getId()));
                }
                linha(indice, nota.getModelo(), nota.getSerie(), nota.getNumero(), nota.getDataEmissao(), nota.getSituacao(),
                        nota.getValorTotal(), nota.getChaveAcesso(), nota.getProtocoloAutorizacao(), xml != null);
            }
            for (var nota : nfces) {
                linha(indice, nota.getModelo(), nota.getSerie(), nota.getNumero(), nota.getDataEmissao(), nota.getSituacao(),
                        nota.getValorTotal(), nota.getChaveAcesso(), nota.getProtocoloAutorizacao(), false);
            }
            for (InutilizacaoNumeracaoNfe i : inutilizacaoRepository.findByEmpresaIdAndSituacao(empresaId,
                    SituacaoInutilizacao.HOMOLOGADA)) {
                Instant data = i.getDataHomologacao();
                if (i.getXmlRetorno() != null && data != null && !data.isBefore(inicio) && data.isBefore(fim)) {
                    incluir(zip, "inutilizacoes/serie" + i.getSerie() + "-" + i.getNumeroInicial() + "-"
                            + i.getNumeroFinal() + ".xml", bytes(i.getXmlRetorno()));
                }
            }
            incluir(zip, "indice.csv", bytes(indice.toString()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return saida.toByteArray();
    }

    private static BusinessException invalido(String mensagem) {
        return new BusinessException(FiscalErrorCode.PACOTE_CONTADOR_INVALIDO, mensagem);
    }

    private static byte[] bytes(String texto) {
        return texto.getBytes(StandardCharsets.UTF_8);
    }

    private static void incluir(ZipOutputStream zip, String nome, byte[] conteudo) throws IOException {
        zip.putNextEntry(new ZipEntry(nome));
        zip.write(conteudo);
        zip.closeEntry();
    }

    private static void linha(StringBuilder csv, String modelo, String serie, Long numero, Instant emissao,
            SituacaoNotaFiscal situacao, BigDecimal valor, String chave, String protocolo, boolean temXml) {
        csv.append(modelo).append(';').append(texto(serie)).append(';').append(numero == null ? "" : numero).append(';')
                .append(emissao == null ? "" : DATA.format(emissao)).append(';').append(situacao).append(';')
                .append(valor == null ? "" : valor.setScale(2, RoundingMode.HALF_UP).toPlainString().replace('.', ','))
                .append(';').append(texto(chave)).append(';').append(texto(protocolo)).append(';')
                .append(temXml ? "sim" : "nao").append("\r\n");
    }

    private static String texto(String valor) {
        return valor == null ? "" : valor.replace(';', ' ');
    }
}
