package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EmpresaFiscalDTO;
import br.com.cactusdigital.erp.fiscal.client.dto.EnderecoClienteDTO;
import br.com.cactusdigital.erp.fiscal.entity.AmbienteFiscal;
import br.com.cactusdigital.erp.fiscal.entity.CteCabecalho;
import br.com.cactusdigital.erp.fiscal.entity.CteComponente;
import br.com.cactusdigital.erp.fiscal.entity.CteDocumentoTransportado;
import br.com.cactusdigital.erp.fiscal.entity.TipoDocumentoTransportado;
import br.com.cactusdigital.erp.fiscal.entity.TipoTomadorCte;
import br.com.cactusdigital.erp.fiscal.exception.FiscalErrorCode;
import com.fincatto.documentofiscal.DFAmbiente;
import com.fincatto.documentofiscal.DFConfig;
import com.fincatto.documentofiscal.DFModelo;
import com.fincatto.documentofiscal.DFUnidadeFederativa;
import com.fincatto.documentofiscal.cte.CTTipoEmissao;
import com.fincatto.documentofiscal.cte400.classes.CTCodigoSituacaoTributariaICMS;
import com.fincatto.documentofiscal.cte400.classes.CTFinalidade;
import com.fincatto.documentofiscal.cte400.classes.CTIndicadorTomador;
import com.fincatto.documentofiscal.cte400.classes.CTModal;
import com.fincatto.documentofiscal.cte400.classes.CTProcessoEmissao;
import com.fincatto.documentofiscal.cte400.classes.CTRetirada;
import com.fincatto.documentofiscal.cte400.classes.CTTipoDocumento;
import com.fincatto.documentofiscal.cte400.classes.CTTipoImpressao;
import com.fincatto.documentofiscal.cte400.classes.CTTipoServico;
import com.fincatto.documentofiscal.cte400.classes.CTTipoRegimeTributario;
import com.fincatto.documentofiscal.cte400.classes.CTTomadorServico;
import com.fincatto.documentofiscal.cte400.classes.CTUnidadeMedida;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNota;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaEndereco;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaEnderecoEmitente;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfo;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormal;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalInfoCarga;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalInfoCargaInformacoesQuantidadeCarga;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalInfoDocumentos;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalInfoDocumentosInfoNFe;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalInfoDocumentosInfoOutros;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalInfoModal;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalInfoModalRodoviario;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoDadosComplementares;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoDestinatario;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoEmitente;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoIdentificacao;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoIdentificacaoTomadorServico3;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostos;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostosICMS;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostosICMS00;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostosICMS45;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostosICMS90;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostosICMSSN;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoRemetente;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoValorPrestacaoServico;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoValorPrestacaoServicoComponentesValorPrestacao;
import com.fincatto.documentofiscal.cte400.utils.CTeGeraChave;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Monta o {@link CTeNota} (modelo 57, leiaute 4.00, modal rodoviário, CT-e normal) a partir do {@link CteCabecalho}.
 * Mesmo escopo do {@code CteIniBuilder}: remetente = o próprio emitente, destinatário = cliente da venda, tomador
 * REMETENTE ou DESTINATARIO ({@code toma3}), só rodoviário, sem expedidor/recebedor, cobrança nem carga perigosa.
 * Documentos transportados ({@code infDoc}): NF-e por chave e "outros"; sem nenhum o CT-e é recusado com 422 (a SEFAZ
 * rejeitaria).
 *
 * <p><b>ICMS</b>: emitente Simples Nacional (CRT 1 ou 4) → grupo {@code ICMSSN} (CST 90, indSN=1). Regime normal →
 * {@code ICMS00} (CST 00), {@code ICMS45} (40/41/51) ou {@code ICMS90} (90); sem CST informado, vale 00 se há alíquota
 * e 40 (isenta) se não há. CST 20 e 60 exigem redução de base / ICMS-ST retido, que o {@link CteCabecalho} ainda não
 * guarda: recusados com 422 em vez de enviar tributação errada. IBS/CBS do CT-e fica para a fase da Reforma no CT-e.</p>
 *
 * <p>No leiaute 4.00 o grupo rodoviário só leva o RNTRC (placa, lotação e data prevista deixaram de existir).
 * A chave é determinística (cCT deriva da data de emissão), então retransmitir um CT-e em {@code ERRO} gera a mesma chave.</p>
 */
@Component
public class CteDocumentoBuilder {

    private static final String CFOP_PADRAO = "5353";
    private static final String VERSAO_PROCESSO = "CactusERP 1.0";

    public CTeNota construir(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario, ClienteFiscalDTO transportadora) {
        if (cte.getDataEmissao() == null) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, "CT-e sem data de emissão");
        }
        EnderecoClienteDTO destino = enderecoDestino(destinatario);
        ZonedDateTime emissao = cte.getDataEmissao().atZone(DFConfig.getTimezoneSP().toZoneId());

        CTeNotaInfo info = new CTeNotaInfo();
        info.setVersao("4.00");
        info.setIdentificacao(identificacao(cte, emitente, destinatario, destino, emissao));
        info.setDadosComplementares(dadosComplementares(cte));
        info.setEmitente(emitente(emitente));
        info.setRemetente(remetente(emitente));
        info.setDestinatario(destinatario(destinatario, destino));
        info.setValorPrestacaoServico(valores(cte));
        info.setInformacoesRelativasImpostos(impostos(cte, emitente));
        info.setCteNormal(normal(cte, transportadora));

        CTeNota nota = new CTeNota();
        nota.setCteNotaInfo(info);
        CTeGeraChave gerador = new CTeGeraChave(nota);
        info.getIdentificacao().setCodigoNumerico(gerador.geraCodigoRandomico());
        info.getIdentificacao().setDigitoVerificador(gerador.getDV());
        info.setIdentificador(gerador.getChaveAcesso());
        return nota;
    }

    private CTeNotaInfoIdentificacao identificacao(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario,
                                                   EnderecoClienteDTO destino, ZonedDateTime emissao) {
        CTeNotaInfoIdentificacao ide = new CTeNotaInfoIdentificacao();
        ide.setCodigoUF(DFUnidadeFederativa.valueOfCodigo(emitente.uf()));
        ide.setCfop(temTexto(cte.getCfop()) ? cte.getCfop() : CFOP_PADRAO);
        ide.setNaturezaOperacao(cte.getNaturezaOperacao());
        ide.setModelo(DFModelo.CTE);
        ide.setSerie(Integer.valueOf(cte.getSerie()));
        ide.setNumero(Math.toIntExact(cte.getNumero()));
        ide.setDataEmissao(emissao);
        ide.setTipoImpressao(CTTipoImpressao.RETRATO);
        ide.setTipoEmissao(CTTipoEmissao.EMISSAO_NORMAL);
        ide.setAmbiente(cte.getAmbiente() == AmbienteFiscal.PRODUCAO ? DFAmbiente.PRODUCAO : DFAmbiente.HOMOLOGACAO);
        ide.setFinalidade(CTFinalidade.NORMAL);
        ide.setProcessoEmissao(CTProcessoEmissao.EMISSOR_CONTRIBUINTE);
        ide.setVersaoProcessoEmissao(VERSAO_PROCESSO);
        ide.setCodigoMunicipioEnvio(String.valueOf(emitente.codigoIbgeMunicipio()));
        ide.setDescricaoMunicipioEnvio(emitente.municipio());
        ide.setSiglaUFEnvio(emitente.uf());
        ide.setModalidadeFrete(CTModal.RODOVIARIO);
        ide.setTipoServico(CTTipoServico.NORMAL);
        ide.setCodigoMunicipioInicio(String.valueOf(emitente.codigoIbgeMunicipio()));
        ide.setDescricaoMunicipioInicio(emitente.municipio());
        ide.setSiglaUfInicio(emitente.uf());
        ide.setCodigoMunicipioFim(String.valueOf(destino.codigoIbgeMunicipio()));
        ide.setDescricaoMunicipioFim(destino.municipio());
        ide.setSiglaUfFim(destino.uf());
        ide.setRetira(CTRetirada.NAO);
        ide.setIndIEToma(indicadorIe(cte.getTomador(), destinatario));
        CTeNotaInfoIdentificacaoTomadorServico3 toma = new CTeNotaInfoIdentificacaoTomadorServico3();
        toma.setTomadorServico(cte.getTomador() == TipoTomadorCte.DESTINATARIO ? CTTomadorServico.DESTINATARIO : CTTomadorServico.REMETENTE);
        ide.setTomadorServico3(toma);
        return ide;
    }

    /** Tomador REMETENTE é o emitente (contribuinte); DESTINATARIO segue a IE do cliente. */
    private static CTIndicadorTomador indicadorIe(TipoTomadorCte tomador, ClienteFiscalDTO destinatario) {
        if (tomador != TipoTomadorCte.DESTINATARIO) {
            return CTIndicadorTomador.CONTRIBUINTE_ICMS;
        }
        String ie = destinatario.inscricaoEstadual();
        if (!temTexto(ie)) {
            return CTIndicadorTomador.NAO_CONTRIBUINTE;
        }
        return "ISENTO".equalsIgnoreCase(ie.strip()) ? CTIndicadorTomador.CONTRIBUINTE_ISENTO : CTIndicadorTomador.CONTRIBUINTE_ICMS;
    }

    private CTeNotaInfoDadosComplementares dadosComplementares(CteCabecalho cte) {
        if (!temTexto(cte.getObservacoesGerais())) {
            return null;
        }
        CTeNotaInfoDadosComplementares dados = new CTeNotaInfoDadosComplementares();
        dados.setObservacaoGeral(cte.getObservacoesGerais());
        return dados;
    }

    private CTeNotaInfoEmitente emitente(EmpresaFiscalDTO empresa) {
        CTeNotaEnderecoEmitente endereco = new CTeNotaEnderecoEmitente();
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
        CTeNotaInfoEmitente emit = new CTeNotaInfoEmitente();
        emit.setCnpj(digitos(empresa.cnpj()));
        emit.setInscricaoEstadual(digitos(empresa.inscricaoEstadual()));
        emit.setRazaoSocial(empresa.razaoSocial());
        if (temTexto(empresa.nomeFantasia())) {
            emit.setNomeFantasia(empresa.nomeFantasia());
        }
        emit.setEnderEmit(endereco);
        emit.setTipoRegimeTributario(switch (empresa.crt() == null ? "3" : empresa.crt()) {
            case "1" -> CTTipoRegimeTributario.SIMPLES_NACIONAL;
            case "2" -> CTTipoRegimeTributario.SIMPLES_NACIONAL_EXCESSO_SUBLIME_RECEITA_BRUTA;
            case "4" -> CTTipoRegimeTributario.SIMPLES_NACIONAL_MEI;
            default -> CTTipoRegimeTributario.REGIME_NORMAL;
        });
        return emit;
    }

    /** Remetente = próprio emitente (empresa vendedora). */
    private CTeNotaInfoRemetente remetente(EmpresaFiscalDTO empresa) {
        CTeNotaEndereco endereco = new CTeNotaEndereco();
        endereco.setLogradouro(empresa.logradouro());
        endereco.setNumero(temTexto(empresa.numero()) ? empresa.numero() : "S/N");
        endereco.setBairro(empresa.bairro());
        endereco.setCodigoMunicipio(String.valueOf(empresa.codigoIbgeMunicipio()));
        endereco.setDescricaoMunicipio(empresa.municipio());
        endereco.setCep(digitos(empresa.cep()));
        endereco.setSiglaUF(empresa.uf());
        CTeNotaInfoRemetente rem = new CTeNotaInfoRemetente();
        rem.setCnpj(digitos(empresa.cnpj()));
        rem.setInscricaoEstadual(digitos(empresa.inscricaoEstadual()));
        rem.setRazaoSocial(empresa.razaoSocial());
        rem.setEndereco(endereco);
        return rem;
    }

    private CTeNotaInfoDestinatario destinatario(ClienteFiscalDTO cliente, EnderecoClienteDTO destino) {
        CTeNotaEndereco endereco = new CTeNotaEndereco();
        endereco.setLogradouro(destino.logradouro());
        endereco.setNumero(temTexto(destino.numero()) ? destino.numero() : "S/N");
        endereco.setBairro(destino.bairro());
        endereco.setCodigoMunicipio(String.valueOf(destino.codigoIbgeMunicipio()));
        endereco.setDescricaoMunicipio(destino.municipio());
        if (temTexto(destino.cep())) {
            endereco.setCep(digitos(destino.cep()));
        }
        endereco.setSiglaUF(destino.uf());
        CTeNotaInfoDestinatario dest = new CTeNotaInfoDestinatario();
        String documento = digitos(cliente.documento());
        if (temTexto(documento)) {
            if (documento.length() == 14) {
                dest.setCnpj(documento);
            } else {
                dest.setCpf(documento);
            }
        }
        if (temTexto(cliente.inscricaoEstadual()) && !"ISENTO".equalsIgnoreCase(cliente.inscricaoEstadual().strip())) {
            dest.setInscricaoEstadual(digitos(cliente.inscricaoEstadual()));
        }
        dest.setRazaoSocial(cliente.nome());
        dest.setEndereco(endereco);
        return dest;
    }

    private CTeNotaInfoValorPrestacaoServico valores(CteCabecalho cte) {
        List<CTeNotaInfoValorPrestacaoServicoComponentesValorPrestacao> componentes = new ArrayList<>();
        for (CteComponente c : cte.getComponentes()) {
            CTeNotaInfoValorPrestacaoServicoComponentesValorPrestacao comp = new CTeNotaInfoValorPrestacaoServicoComponentesValorPrestacao();
            comp.setNomeComponente(c.getNome());
            comp.setValorComponente(escala(c.getValor(), 2));
            componentes.add(comp);
        }
        CTeNotaInfoValorPrestacaoServico v = new CTeNotaInfoValorPrestacaoServico();
        v.setValorTotalPrestacaoServico(escala(cte.getValorTotalServico(), 2));
        v.setValorReceber(escala(cte.getValorReceber() != null ? cte.getValorReceber() : cte.getValorTotalServico(), 2));
        if (!componentes.isEmpty()) {
            v.setComponentesValorPrestacao(componentes);
        }
        return v;
    }

    private CTeNotaInfoInformacoesRelativasImpostos impostos(CteCabecalho cte, EmpresaFiscalDTO emitente) {
        CTeNotaInfoInformacoesRelativasImpostosICMS icms = new CTeNotaInfoInformacoesRelativasImpostosICMS();
        if (simplesNacional(emitente)) {
            CTeNotaInfoInformacoesRelativasImpostosICMSSN sn = new CTeNotaInfoInformacoesRelativasImpostosICMSSN();
            sn.setCodigoSituacaoTributaria(CTCodigoSituacaoTributariaICMS.OUTROS);
            sn.setIndicadorSN("1");
            icms.setIcmssn(sn);
        } else {
            String cst = temTexto(cte.getCst()) ? cte.getCst() : (cte.getAliquotaIcms() != null ? "00" : "40");
            switch (cst) {
                case "00" -> {
                    var g = new CTeNotaInfoInformacoesRelativasImpostosICMS00();
                    g.setCodigoSituacaoTributaria(CTCodigoSituacaoTributariaICMS.TRIBUTACAO_INTEGRALMENTE);
                    g.setBaseCalculoICMS(escala(cte.getBaseCalculoIcms(), 2));
                    g.setAliquotaICMS(escala(cte.getAliquotaIcms(), 2));
                    g.setValorICMS(escala(cte.getValorIcms(), 2));
                    icms.setIcms00(g);
                }
                case "40", "41", "51" -> {
                    var g = new CTeNotaInfoInformacoesRelativasImpostosICMS45();
                    g.setCodigoSituacaoTributaria(switch (cst) {
                        case "40" -> CTCodigoSituacaoTributariaICMS.ISENTA;
                        case "41" -> CTCodigoSituacaoTributariaICMS.NAO_TRIBUTADO;
                        default -> CTCodigoSituacaoTributariaICMS.DIFERIMENTO;
                    });
                    icms.setIcms45(g);
                }
                case "90" -> {
                    var g = new CTeNotaInfoInformacoesRelativasImpostosICMS90();
                    g.setCodigoSituacaoTributaria(CTCodigoSituacaoTributariaICMS.OUTROS);
                    g.setBaseCalculoICMS(escala(cte.getBaseCalculoIcms(), 2));
                    g.setAliquotaICMS(escala(cte.getAliquotaIcms(), 2));
                    g.setValorICMS(escala(cte.getValorIcms(), 2));
                    icms.setIcms90(g);
                }
                default -> throw new BusinessException(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA,
                        "CST " + cst + " do ICMS do CT-e ainda não é suportado (use 00, 40, 41, 51 ou 90)");
            }
        }
        CTeNotaInfoInformacoesRelativasImpostos imp = new CTeNotaInfoInformacoesRelativasImpostos();
        imp.setIcms(icms);
        return imp;
    }

    private CTeNotaInfoCTeNormal normal(CteCabecalho cte, ClienteFiscalDTO transportadora) {
        List<CTeNotaInfoCTeNormalInfoCargaInformacoesQuantidadeCarga> quantidades = new ArrayList<>();
        if (cte.getPesoBruto() != null) {
            quantidades.add(quantidade(CTUnidadeMedida.KG, "PESO BRUTO", cte.getPesoBruto()));
        }
        if (cte.getQuantidadeVolume() != null) {
            quantidades.add(quantidade(CTUnidadeMedida.UNIDADE, "VOLUMES", cte.getQuantidadeVolume()));
        }
        CTeNotaInfoCTeNormalInfoCarga carga = new CTeNotaInfoCTeNormalInfoCarga();
        carga.setValorTotalCarga(escala(cte.getValorTotalCarga(), 2));
        carga.setDescricaoProdutoPredominante(cte.getProdutoPredominante());
        carga.setInformacoesQuantidadeCarga(quantidades);

        CTeNotaInfoCTeNormalInfoModalRodoviario rodo = new CTeNotaInfoCTeNormalInfoModalRodoviario();
        rodo.setRntrc(temTexto(cte.getRntrc()) ? cte.getRntrc() : (transportadora != null ? transportadora.rntrc() : null));
        CTeNotaInfoCTeNormalInfoModal modal = new CTeNotaInfoCTeNormalInfoModal();
        modal.setVersao("4.00");
        modal.setRodoviario(rodo);

        CTeNotaInfoCTeNormal normal = new CTeNotaInfoCTeNormal();
        normal.setInfoCarga(carga);
        normal.setInfoDocumentos(documentos(cte));
        normal.setInfoModal(modal);
        return normal;
    }

    private static CTeNotaInfoCTeNormalInfoDocumentos documentos(CteCabecalho cte) {
        if (cte.getDocumentos().isEmpty()) {
            throw new BusinessException(FiscalErrorCode.CTE_SEM_DOCUMENTOS);
        }
        List<CTeNotaInfoCTeNormalInfoDocumentosInfoNFe> nfes = new ArrayList<>();
        List<CTeNotaInfoCTeNormalInfoDocumentosInfoOutros> outros = new ArrayList<>();
        for (CteDocumentoTransportado d : cte.getDocumentos()) {
            if (d.getTipo() == TipoDocumentoTransportado.NFE) {
                if (!temTexto(d.getChaveNfe())) {
                    throw new BusinessException(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO, "NF-e transportada sem chave de acesso");
                }
                var nfe = new CTeNotaInfoCTeNormalInfoDocumentosInfoNFe();
                nfe.setChave(d.getChaveNfe());
                nfes.add(nfe);
            } else {
                CTTipoDocumento tipo = temTexto(d.getTipoDocumento()) ? CTTipoDocumento.valueOfCodigo(d.getTipoDocumento()) : null;
                if (tipo == null) {
                    throw new BusinessException(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO, "Documento 'outros' sem tipo válido (00, 10, 59, 65 ou 99)");
                }
                if (tipo == CTTipoDocumento.OUTROS && !temTexto(d.getDescricao())) {
                    throw new BusinessException(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO, "Documento tipo 99 exige descrição");
                }
                var o = new CTeNotaInfoCTeNormalInfoDocumentosInfoOutros();
                o.setTipoDocumento(tipo);
                if (temTexto(d.getDescricao())) {
                    o.setDescricao(d.getDescricao());
                }
                if (temTexto(d.getNumero())) {
                    o.setNumero(d.getNumero());
                }
                if (d.getDataEmissao() != null) {
                    o.setDataEmissao(d.getDataEmissao());
                }
                if (d.getValor() != null) {
                    o.setValorDocumentoFiscal(escala(d.getValor(), 2));
                }
                outros.add(o);
            }
        }
        if (!nfes.isEmpty() && !outros.isEmpty()) {
            // O XSD do infDoc é uma escolha: NF-e por chave OU documentos diversos, nunca os dois no mesmo CT-e.
            throw new BusinessException(FiscalErrorCode.CTE_DOCUMENTO_INVALIDO, "Um CT-e leva NF-e por chave ou documentos 'outros', não os dois");
        }
        var infoDocumentos = new CTeNotaInfoCTeNormalInfoDocumentos();
        if (!nfes.isEmpty()) {
            infoDocumentos.setInfoNFe(nfes);
        }
        if (!outros.isEmpty()) {
            infoDocumentos.setInfoOutros(outros);
        }
        return infoDocumentos;
    }

    private static CTeNotaInfoCTeNormalInfoCargaInformacoesQuantidadeCarga quantidade(CTUnidadeMedida unidade, String tipo, BigDecimal valor) {
        var q = new CTeNotaInfoCTeNormalInfoCargaInformacoesQuantidadeCarga();
        q.setUnidadeMedida(unidade);
        q.setTipoMedia(tipo);
        q.setQuantidade(escala(valor, 4));
        return q;
    }

    private static boolean simplesNacional(EmpresaFiscalDTO emitente) {
        return "1".equals(emitente.crt()) || "4".equals(emitente.crt());
    }

    private static EnderecoClienteDTO enderecoDestino(ClienteFiscalDTO destinatario) {
        EnderecoClienteDTO e = destinatario.enderecos() != null && !destinatario.enderecos().isEmpty() ? destinatario.enderecos().get(0) : null;
        if (e == null || e.codigoIbgeMunicipio() == null || !temTexto(e.uf())) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, "Destinatário do CT-e sem endereço/município IBGE");
        }
        return e;
    }

    // As bibliotecas recusam casas além do leiaute (lançam, não arredondam): todo valor passa por aqui.
    private static BigDecimal escala(BigDecimal valor, int casas) {
        return (valor == null ? BigDecimal.ZERO : valor).setScale(casas, RoundingMode.HALF_UP);
    }

    private static boolean temTexto(String valor) {
        return valor != null && !valor.isBlank();
    }

    private static String digitos(String valor) {
        return valor == null ? null : valor.replaceAll("\\D", "");
    }
}
