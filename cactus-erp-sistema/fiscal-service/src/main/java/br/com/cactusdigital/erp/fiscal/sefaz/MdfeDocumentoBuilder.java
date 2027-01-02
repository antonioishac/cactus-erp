package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.MdfeCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.MdfeDocumentoVinculado;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFConfig;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFModalidadeTransporte;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFProcessoEmissao;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoCarroceria;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoEmissao;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoEmitente;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoRodado;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoCargaProdutoPredominante;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoInfPag;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoInfPagComp;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoResponsavelSeguro;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFUnidadeMedidaPesoBrutoCarga;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfo;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoEmitente;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoEmitenteEndereco;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoIdentificacao;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoIdentificacaoMunicipioCarregamento;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoInformacoesCTe;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoInformacoesDocumentos;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoInformacoesMunicipioDescarga;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoInformacoesNFe;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModal;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviario;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioANTT;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioInfCIOT;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioInfContratante;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioInfPag;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioInfPagBanco;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioInfPagComp;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoProdutoPredominante;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoProdutoPredominanteInfLotacao;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoProdutoPredominanteInfLotacaoLocalCarrega;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoProdutoPredominanteInfLotacaoLocalDescarrega;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoSeguro;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoSeguroInfo;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoSeguroResponsavel;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioVeiculoCondutor;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioVeiculoTracao;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoTotal;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFRespTec;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFe;
import com.fincatto.documentofiscal.mdfe3.utils.MDFGeraChave;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Monta o {@link MDFe} (modelo 58, modal rodoviário, leiaute 3.00) a partir do {@link MdfeCabecalho}. Mesmo escopo e
 * as mesmas simplificações do {@code MdfeIniBuilder} (ver Javadoc de {@link MdfeCabecalho}): só viagem intra-UF, um
 * município de carregamento (o do emitente), um veículo de tração e um condutor. Os documentos vinculados são CT-e
 * próprios ({@code tpEmit=1}) ou, na carga própria ({@code tpEmit=2}), NF-e da própria empresa, sem seguro, CIOT,
 * contratante nem pagamento de frete.
 *
 * <p>Como prestador de serviço ({@code tpEmit=1}) leva seguro da carga, produto predominante, CIOT e contratante; com um
 * único CT-e (lotação) também NCM, CEPs e pagamento do frete. Sem proprietário de veículo não há {@code tpTransp}
 * (rejeição 745). {@code tpRod}/{@code tpCar} vêm do manifesto (sem valor, 06 outros e 02 fechada/baú).</p>
 *
 * <p>A chave é determinística: {@code cMDF} deriva da data de emissão (biblioteca), então retransmitir um MDF-e em
 * {@code ERRO} com a mesma data produz a mesma chave e a SEFAZ responde duplicidade, reconciliada por consulta.</p>
 */
@Component
public class MdfeDocumentoBuilder {

    private static final String VERSAO_PROCESSO = "CactusERP 1.0";

    private final FiscalProperties properties;

    public MdfeDocumentoBuilder(FiscalProperties properties) {
        this.properties = properties;
    }

    public MDFe construir(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente) {
        if (mdfe.getDataEmissao() == null) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, "MDF-e sem data de emissão");
        }
        ZonedDateTime emissao = mdfe.getDataEmissao().atZone(DFConfig.getTimezoneSP().toZoneId());

        MDFInfo info = new MDFInfo();
        info.setIdentificacao(identificacao(mdfe, emitente, emissao));
        exigirDados(mdfe);
        info.setEmitente(emitente(emitente));
        info.setMdfInfoModal(modal(mdfe));
        info.setInformacoesDocumentos(documentos(mdfe));
        if (!cargaPropria(mdfe)) {
            info.setSeguro(List.of(seguro(mdfe)));
        }
        info.setProdPred(produtoPredominante(mdfe));
        info.setInfoTotal(total(mdfe));
        responsavelTecnico(info);

        MDFe doc = new MDFe();
        doc.setInfo(info);
        MDFGeraChave gerador = new MDFGeraChave(doc);
        info.getIdentificacao().setCodigoNumerico(gerador.geraCodigoRandomico());
        info.getIdentificacao().setDigitoVerificador(gerador.getDV());
        info.setIdentificador(gerador.getChaveAcesso());
        return doc;
    }

    private MDFInfoIdentificacao identificacao(MdfeCabecalho mdfe, EmpresaFiscalDTO emitente, ZonedDateTime emissao) {
        DFUnidadeFederativa uf = DFUnidadeFederativa.valueOfCodigo(mdfe.getUf());
        MDFInfoIdentificacao ide = new MDFInfoIdentificacao();
        ide.setCodigoUF(DFUnidadeFederativa.valueOfCodigo(emitente.uf()));
        ide.setAmbiente(mdfe.getAmbiente() == AmbienteFiscal.PRODUCAO ? DFAmbiente.PRODUCAO : DFAmbiente.HOMOLOGACAO);
        ide.setTipoEmitente(cargaPropria(mdfe) ? MDFTipoEmitente.TRANSPORTADOR_CARGA_PROPRIA
                : MDFTipoEmitente.PRESTADOR_SERVICO_TRANSPORTE);
        ide.setSerie(Integer.valueOf(mdfe.getSerie()));
        ide.setNumero(Math.toIntExact(mdfe.getNumero()));
        ide.setModalidadeFrete(MDFModalidadeTransporte.RODOVIARIO);
        ide.setDataEmissao(emissao);
        ide.setTipoEmissao(MDFTipoEmissao.NORMAL);
        ide.setProcessoEmissao(MDFProcessoEmissao.EMISSOR_CONTRIBUINTE);
        ide.setVersaoProcessoEmissao(VERSAO_PROCESSO);
        ide.setUnidadeFederativaInicio(uf);
        ide.setUnidadeFederativaFim(uf);
        MDFInfoIdentificacaoMunicipioCarregamento carga = new MDFInfoIdentificacaoMunicipioCarregamento();
        carga.setCodigoMunicipioCarregamento(String.valueOf(mdfe.getMunicipioCarregamentoCodigoIbge()));
        carga.setNomeMunicipioCarregamento(mdfe.getMunicipioCarregamentoNome());
        ide.setMunicipioCarregamentos(List.of(carga));
        if (mdfe.getDataInicioViagem() != null) {
            // Nunca antes da emissão (a SEFAZ rejeita); data futura vale desde o início do dia.
            ZonedDateTime inicio = mdfe.getDataInicioViagem().atStartOfDay(emissao.getZone());
            ide.setDataHoraDoInicioViagem(inicio.isBefore(emissao) ? emissao : inicio);
        }
        return ide;
    }

    private MDFInfoEmitente emitente(EmpresaFiscalDTO empresa) {
        MDFInfoEmitenteEndereco endereco = new MDFInfoEmitenteEndereco();
        endereco.setLogradouro(empresa.logradouro());
        endereco.setNumero(temTexto(empresa.numero()) ? empresa.numero() : "S/N");
        if (temTexto(empresa.complemento())) {
            endereco.setComplemento(empresa.complemento());
        }
        endereco.setBairro(empresa.bairro());
        endereco.setCodigoMunicipio(String.valueOf(empresa.codigoIbgeMunicipio()));
        endereco.setDescricaoMunicipio(empresa.municipio());
        endereco.setCep(digitos(empresa.cep()));
        endereco.setSiglaUF(empresa.uf());
        if (temTexto(empresa.telefone())) {
            endereco.setTelefone(digitos(empresa.telefone()));
        }
        MDFInfoEmitente emit = new MDFInfoEmitente();
        emit.setCnpj(digitos(empresa.cnpj()));
        emit.setInscricaoEstadual(digitos(empresa.inscricaoEstadual()));
        emit.setRazaoSocial(empresa.razaoSocial());
        if (temTexto(empresa.nomeFantasia())) {
            emit.setNomeFantasia(empresa.nomeFantasia());
        }
        emit.setEndereco(endereco);
        return emit;
    }

    private MDFInfoModal modal(MdfeCabecalho mdfe) {
        MDFInfoModalRodoviarioVeiculoCondutor condutor = new MDFInfoModalRodoviarioVeiculoCondutor();
        condutor.setNomeCondutor(mdfe.getCondutorNome());
        condutor.setCpf(digitos(mdfe.getCondutorCpf()));

        MDFInfoModalRodoviarioVeiculoTracao tracao = new MDFInfoModalRodoviarioVeiculoTracao();
        tracao.setPlaca(mdfe.getVeiculoPlaca());
        if (temTexto(mdfe.getVeiculoRenavam())) {
            tracao.setRenavam(mdfe.getVeiculoRenavam());
        }
        tracao.setTara(inteiro(mdfe.getVeiculoTaraKg()));
        tracao.setCapacidadeKG(inteiro(mdfe.getVeiculoCapacidadeKg()));
        tracao.setTipoRodado(Arrays.stream(MDFTipoRodado.values())
                .filter(t -> t.getCodigo().equals(mdfe.getTipoRodado())).findFirst().orElse(MDFTipoRodado.OUTROS));
        tracao.setTipoCarroceria(Arrays.stream(MDFTipoCarroceria.values())
                .filter(t -> t.getCodigo().equals(mdfe.getTipoCarroceria())).findFirst().orElse(MDFTipoCarroceria.FECHADA_BAU));
        tracao.setUnidadeFederativa(DFUnidadeFederativa.valueOfCodigo(mdfe.getVeiculoUf()));
        tracao.setCondutor(List.of(condutor));

        MDFInfoModalRodoviario rodoviario = new MDFInfoModalRodoviario();
        rodoviario.setMdfInfoModalRodoviarioANTT(antt(mdfe));
        rodoviario.setVeiculoTracao(tracao);

        MDFInfoModal modal = new MDFInfoModal();
        modal.setVersao("3.00");
        modal.setRodoviario(rodoviario);
        return modal;
    }

    /** Carga própria não tem serviço contratado: sem CIOT, contratante nem pagamento; {@code infANTT} só com RNTRC. */
    private static MDFInfoModalRodoviarioANTT antt(MdfeCabecalho mdfe) {
        if (cargaPropria(mdfe) && !temTexto(mdfe.getRntrc())) {
            return null;
        }
        MDFInfoModalRodoviarioANTT antt = new MDFInfoModalRodoviarioANTT();
        antt.setRntrc(mdfe.getRntrc());
        if (cargaPropria(mdfe)) {
            return antt;
        }
        antt.setInfCIOT(List.of(ciot(mdfe)));
        antt.setInfContratante(Arrays.stream(mdfe.getContratanteDocumentos().split(",")).map(MdfeDocumentoBuilder::contratante).toList());
        if (lotacao(mdfe)) {
            antt.setInfPag(List.of(pagamento(mdfe)));
        }
        return antt;
    }

    private static boolean cargaPropria(MdfeCabecalho mdfe) {
        return MdfeCabecalho.CARGA_PROPRIA.equals(mdfe.getTipoEmitente());
    }

    /** MDF-e gravado antes destes campos (ou incompleto) é recusado com clareza, sem chegar à SEFAZ. */
    private static void exigirDados(MdfeCabecalho mdfe) {
        if (cargaPropria(mdfe)) {
            exigirDadosCargaPropria(mdfe);
            return;
        }
        String falta = !temTexto(mdfe.getSeguroApolice()) || !temTexto(mdfe.getSeguroAverbacao()) || !temTexto(mdfe.getSeguradoraCnpj()) ? "seguro da carga"
                : !temTexto(mdfe.getTipoCarga()) || !temTexto(mdfe.getProdutoPredominante()) ? "produto predominante"
                : !temTexto(mdfe.getCiot()) ? "CIOT"
                : !temTexto(mdfe.getContratanteDocumentos()) ? "contratante"
                : !temTexto(mdfe.getRntrc()) ? "RNTRC"
                : mdfe.getPesoBrutoTotal() == null || mdfe.getPesoBrutoTotal().signum() <= 0 ? "peso bruto da carga (frete da venda)"
                : lotacao(mdfe) && (mdfe.getValorFrete() == null || !temTexto(mdfe.getProdutoNcm())) ? "NCM e pagamento da carga lotação"
                : null;
        if (falta != null) {
            throw new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS, "MDF-e sem " + falta + ": gere um novo manifesto");
        }
    }

    private static void exigirDadosCargaPropria(MdfeCabecalho mdfe) {
        String falta = !temTexto(mdfe.getTipoCarga()) || !temTexto(mdfe.getProdutoPredominante()) ? "produto predominante"
                : mdfe.getPesoBrutoTotal() == null || mdfe.getPesoBrutoTotal().signum() <= 0 ? "peso bruto da carga"
                : lotacao(mdfe) && (!temTexto(mdfe.getProdutoNcm()) || !temTexto(mdfe.getCepCarregamento())
                        || !temTexto(mdfe.getCepDescarga())) ? "NCM e CEPs da carga lotação"
                : null;
        if (falta != null) {
            throw new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS, "MDF-e sem " + falta + ": gere um novo manifesto");
        }
    }

    private static boolean lotacao(MdfeCabecalho mdfe) {
        return mdfe.getDocumentos().size() == 1;
    }

    private static MDFInfoSeguro seguro(MdfeCabecalho mdfe) {
        MDFInfoSeguroResponsavel responsavel = new MDFInfoSeguroResponsavel();
        boolean contratante = "CONTRATANTE".equals(mdfe.getSeguroResponsavel());
        responsavel.setResponsavelSeguro(contratante ? MDFTipoResponsavelSeguro.CONTRATANTE_MDFE : MDFTipoResponsavelSeguro.EMITENTE_MDFE);
        if (contratante) {
            String documento = mdfe.getContratanteDocumentos().split(",")[0];
            if (documento.length() == 14) {
                responsavel.setCnpj(documento);
            } else {
                responsavel.setCpf(documento);
            }
        }
        MDFInfoSeguroInfo seguradora = new MDFInfoSeguroInfo();
        seguradora.setSeguradora(mdfe.getSeguradoraNome());
        seguradora.setCnpj(mdfe.getSeguradoraCnpj());
        MDFInfoSeguro seguro = new MDFInfoSeguro();
        seguro.setResponsavelSeguro(responsavel);
        seguro.setInfo(seguradora);
        seguro.setApolice(mdfe.getSeguroApolice());
        seguro.setAverbacao(List.of(mdfe.getSeguroAverbacao()));
        return seguro;
    }

    private static MDFInfoProdutoPredominante produtoPredominante(MdfeCabecalho mdfe) {
        MDFInfoProdutoPredominante produto = new MDFInfoProdutoPredominante();
        produto.setTpCarga(Arrays.stream(MDFTipoCargaProdutoPredominante.values())
                .filter(t -> t.getCodigo().equals(mdfe.getTipoCarga())).findFirst()
                .orElseThrow(() -> new BusinessException(FiscalErrorCode.MDFE_DADOS_OBRIGATORIOS, "Tipo de carga inválido")));
        produto.setXProd(mdfe.getProdutoPredominante());
        if (temTexto(mdfe.getProdutoNcm())) {
            produto.setNCM(mdfe.getProdutoNcm());
        }
        if (lotacao(mdfe)) {
            var carrega = new MDFInfoProdutoPredominanteInfLotacaoLocalCarrega();
            carrega.setCEP(mdfe.getCepCarregamento());
            var descarrega = new MDFInfoProdutoPredominanteInfLotacaoLocalDescarrega();
            descarrega.setCEP(mdfe.getCepDescarga());
            var lotacao = new MDFInfoProdutoPredominanteInfLotacao();
            lotacao.setInfLocalCarrega(carrega);
            lotacao.setInfLocalDescarrega(descarrega);
            produto.setInfLotacao(lotacao);
        }
        return produto;
    }

    private static MDFInfoModalRodoviarioInfCIOT ciot(MdfeCabecalho mdfe) {
        MDFInfoModalRodoviarioInfCIOT ciot = new MDFInfoModalRodoviarioInfCIOT();
        ciot.setCiot(mdfe.getCiot());
        if (mdfe.getCiotDocumento().length() == 14) {
            ciot.setCnpj(mdfe.getCiotDocumento());
        } else {
            ciot.setCpf(mdfe.getCiotDocumento());
        }
        return ciot;
    }

    private static MDFInfoModalRodoviarioInfContratante contratante(String documento) {
        MDFInfoModalRodoviarioInfContratante contratante = new MDFInfoModalRodoviarioInfContratante();
        if (documento.length() == 14) {
            contratante.setCnpj(documento);
        } else {
            contratante.setCpf(documento);
        }
        return contratante;
    }

    /** Frete à vista, um componente (04 - frete) igual ao valor do contrato (rejeição 746). */
    private static MDFInfoModalRodoviarioInfPag pagamento(MdfeCabecalho mdfe) {
        String pagador = mdfe.getContratanteDocumentos().split(",")[0];
        MDFInfoModalRodoviarioInfPag pag = new MDFInfoModalRodoviarioInfPag();
        if (pagador.length() == 14) {
            pag.setCnpj(pagador);
        } else {
            pag.setCpf(pagador);
        }
        MDFInfoModalRodoviarioInfPagComp frete = new MDFInfoModalRodoviarioInfPagComp();
        frete.setTpComp(MDFTipoInfPagComp.FRETE);
        frete.setVComp(escala(mdfe.getValorFrete(), 2));
        pag.setComp(List.of(frete));
        pag.setVContrato(escala(mdfe.getValorFrete(), 2));
        pag.setIndPag(MDFTipoInfPag.A_VISTA);
        MDFInfoModalRodoviarioInfPagBanco banco = new MDFInfoModalRodoviarioInfPagBanco();
        if (temTexto(mdfe.getPagamentoPix())) {
            banco.setPIX(mdfe.getPagamentoPix());
        } else if (temTexto(mdfe.getPagamentoIpef())) {
            banco.setCNPJIPEF(mdfe.getPagamentoIpef());
        } else {
            banco.setCodBanco(mdfe.getPagamentoBanco());
            banco.setCodAgencia(mdfe.getPagamentoAgencia());
        }
        pag.setInfBanc(banco);
        return pag;
    }

    /** Um município de descarga por código IBGE distinto, cada um com os CT-e que desceram ali. */
    private MDFInfoInformacoesDocumentos documentos(MdfeCabecalho mdfe) {
        Map<Integer, List<MdfeDocumentoVinculado>> porMunicipio = new LinkedHashMap<>();
        mdfe.getDocumentos().forEach(d -> porMunicipio
                .computeIfAbsent(d.getMunicipioDescargaCodigoIbge(), k -> new ArrayList<>()).add(d));

        List<MDFInfoInformacoesMunicipioDescarga> municipios = new ArrayList<>();
        for (List<MdfeDocumentoVinculado> docs : porMunicipio.values()) {
            List<MDFInfoInformacoesCTe> ctes = new ArrayList<>();
            List<MDFInfoInformacoesNFe> notas = new ArrayList<>();
            for (MdfeDocumentoVinculado d : docs) {
                if (d.getNotaFiscal() != null) {
                    MDFInfoInformacoesNFe nota = new MDFInfoInformacoesNFe();
                    nota.setChaveNFe(d.getNotaFiscal().getChaveAcesso());
                    notas.add(nota);
                } else {
                    MDFInfoInformacoesCTe cte = new MDFInfoInformacoesCTe();
                    cte.setChaveCTe(d.getCteCabecalho().getChaveAcesso());
                    ctes.add(cte);
                }
            }
            MDFInfoInformacoesMunicipioDescarga municipio = new MDFInfoInformacoesMunicipioDescarga();
            municipio.setMunicipioDescarga(String.valueOf(docs.get(0).getMunicipioDescargaCodigoIbge()));
            municipio.setxMunDescarga(docs.get(0).getMunicipioDescargaNome());
            if (!ctes.isEmpty()) {
                municipio.setInfCTe(ctes);
            }
            if (!notas.isEmpty()) {
                municipio.setInfNFe(notas);
            }
            municipios.add(municipio);
        }
        MDFInfoInformacoesDocumentos infDoc = new MDFInfoInformacoesDocumentos();
        infDoc.setInformacoesMunicipioDescargas(municipios);
        return infDoc;
    }

    private MDFInfoTotal total(MdfeCabecalho mdfe) {
        MDFInfoTotal total = new MDFInfoTotal();
        if (cargaPropria(mdfe)) {
            total.setQtdeNFe(String.valueOf(mdfe.getDocumentos().size()));
        } else {
            total.setQtdeCTe(String.valueOf(mdfe.getDocumentos().size()));
        }
        total.setValorTotalCarga(escala(mdfe.getValorTotalCarga(), 2));
        total.setUnidadeMedidaPesoBrutoCarga(MDFUnidadeMedidaPesoBrutoCarga.KG);
        total.setPesoCarga(escala(mdfe.getPesoBrutoTotal(), 4));
        return total;
    }

    private void responsavelTecnico(MDFInfo info) {
        FiscalProperties.ResponsavelTecnico r = properties.responsavelTecnico();
        if (r == null || !temTexto(r.cnpj())) {
            return;
        }
        MDFRespTec resp = new MDFRespTec();
        resp.setCNPJ(digitos(r.cnpj()));
        resp.setXContato(r.contato());
        resp.setEmail(r.email());
        resp.setFone(digitos(r.telefone()));
        info.setInfRespTec(resp);
    }

    // As bibliotecas recusam casas além do leiaute (lançam, não arredondam): todo valor passa por aqui.
    private static BigDecimal escala(BigDecimal valor, int casas) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(casas, RoundingMode.HALF_UP);
    }

    private static String inteiro(BigDecimal valor) {
        return valor == null ? "0" : valor.setScale(0, RoundingMode.HALF_UP).toPlainString();
    }

    private static boolean temTexto(String valor) {
        return valor != null && !valor.isBlank();
    }

    private static String digitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }
}
