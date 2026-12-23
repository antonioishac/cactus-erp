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
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFTipoTranportador;
import com.fincatto.documentofiscal.mdfe3.classes.def.MDFUnidadeMedidaPesoBrutoCarga;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfo;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoEmitente;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoEmitenteEndereco;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoIdentificacao;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoIdentificacaoMunicipioCarregamento;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoInformacoesCTe;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoInformacoesDocumentos;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoInformacoesMunicipioDescarga;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModal;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviario;
import com.fincatto.documentofiscal.mdfe3.classes.nota.MDFInfoModalRodoviarioANTT;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Monta o {@link MDFe} (modelo 58, modal rodoviário, leiaute 3.00) a partir do {@link MdfeCabecalho}. Mesmo escopo e
 * as mesmas simplificações do {@code MdfeIniBuilder} (ver Javadoc de {@link MdfeCabecalho}): só viagem intra-UF, um
 * município de carregamento (o do emitente), um veículo de tração e um condutor; documentos vinculados são CT-e
 * próprios ({@code tpEmit=1}).
 *
 * <p>Premissas a confirmar com a empresa de teste (registradas no BACKLOG A3-06): {@code tpTransp=1} (ETC) quando o
 * emitente é prestador de serviço; {@code tpRod=06} (outros) e {@code tpCar=02} (fechada/baú) por falta de campo próprio.</p>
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
        info.setEmitente(emitente(emitente));
        info.setMdfInfoModal(modal(mdfe));
        info.setInformacoesDocumentos(documentos(mdfe));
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
        ide.setTipoEmitente(MDFTipoEmitente.PRESTADOR_SERVICO_TRANSPORTE);
        ide.setTipoTranportador(MDFTipoTranportador.ETC);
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
        MDFInfoModalRodoviarioANTT antt = new MDFInfoModalRodoviarioANTT();
        antt.setRntrc(mdfe.getRntrc());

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
        tracao.setTipoRodado(MDFTipoRodado.OUTROS);
        tracao.setTipoCarroceria(MDFTipoCarroceria.FECHADA_BAU);
        tracao.setUnidadeFederativa(DFUnidadeFederativa.valueOfCodigo(mdfe.getVeiculoUf()));
        tracao.setCondutor(List.of(condutor));

        MDFInfoModalRodoviario rodoviario = new MDFInfoModalRodoviario();
        rodoviario.setMdfInfoModalRodoviarioANTT(antt);
        rodoviario.setVeiculoTracao(tracao);

        MDFInfoModal modal = new MDFInfoModal();
        modal.setVersao("3.00");
        modal.setRodoviario(rodoviario);
        return modal;
    }

    /** Um município de descarga por código IBGE distinto, cada um com os CT-e que desceram ali. */
    private MDFInfoInformacoesDocumentos documentos(MdfeCabecalho mdfe) {
        Map<Integer, List<MdfeDocumentoVinculado>> porMunicipio = new LinkedHashMap<>();
        mdfe.getDocumentos().forEach(d -> porMunicipio
                .computeIfAbsent(d.getMunicipioDescargaCodigoIbge(), k -> new ArrayList<>()).add(d));

        List<MDFInfoInformacoesMunicipioDescarga> municipios = new ArrayList<>();
        for (List<MdfeDocumentoVinculado> docs : porMunicipio.values()) {
            List<MDFInfoInformacoesCTe> ctes = new ArrayList<>();
            for (MdfeDocumentoVinculado d : docs) {
                MDFInfoInformacoesCTe cte = new MDFInfoInformacoesCTe();
                cte.setChaveCTe(d.getCteCabecalho().getChaveAcesso());
                ctes.add(cte);
            }
            MDFInfoInformacoesMunicipioDescarga municipio = new MDFInfoInformacoesMunicipioDescarga();
            municipio.setMunicipioDescarga(String.valueOf(docs.get(0).getMunicipioDescargaCodigoIbge()));
            municipio.setxMunDescarga(docs.get(0).getMunicipioDescargaNome());
            municipio.setInfCTe(ctes);
            municipios.add(municipio);
        }
        MDFInfoInformacoesDocumentos infDoc = new MDFInfoInformacoesDocumentos();
        infDoc.setInformacoesMunicipioDescargas(municipios);
        return infDoc;
    }

    private MDFInfoTotal total(MdfeCabecalho mdfe) {
        MDFInfoTotal total = new MDFInfoTotal();
        total.setQtdeCTe(String.valueOf(mdfe.getDocumentos().size()));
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
