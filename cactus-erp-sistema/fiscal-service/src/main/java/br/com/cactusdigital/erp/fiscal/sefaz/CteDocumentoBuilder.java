package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.entity.CteDuplicata;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalCobrancaDuplicata;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalCobrancaFatura;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoCTeNormalCobranca;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoIdentificacaoTomadorServico4;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoRecebedorCarga;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoExpedidorCarga;
import br.com.cactusdigital.erp.common.exception.BusinessException;
import br.com.cactusdigital.erp.fiscal.client.dto.AliquotaIbsCbsDTO;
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
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostosICMSPartilha;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoRemetente;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoInformacoesRelativasImpostosIBSCBS;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoResponsavelTecnico;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeTTribSN;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeTTribSNCBS;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeTTribSNIBS;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoValorPrestacaoServico;
import com.fincatto.documentofiscal.cte400.classes.nota.CTeNotaInfoValorPrestacaoServicoComponentesValorPrestacao;
import com.fincatto.documentofiscal.cte400.utils.CTeGeraChave;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.stereotype.Component;

/**
 * Monta o {@link CTeNota} (modelo 57, leiaute 4.00, modal rodoviário, CT-e normal) a partir do {@link CteCabecalho}.
 * Mesmo escopo do {@code CteIniBuilder}: remetente = o próprio emitente, destinatário = cliente da venda, tomador
 * os cinco tomadores ({@code toma3}/{@code toma4}), expedidor/recebedor e cobrança opcionais; só rodoviário, sem carga perigosa.
 * Documentos transportados ({@code infDoc}): NF-e por chave e "outros"; sem nenhum o CT-e é recusado com 422 (a SEFAZ
 * rejeitaria).
 *
 * <p><b>ICMS</b>: emitente Simples Nacional (CRT 1 ou 4) → grupo {@code ICMSSN} (CST 90, indSN=1). Regime normal →
 * {@code ICMS00} (CST 00), {@code ICMS45} (40/41/51) ou {@code ICMS90} (90); sem CST informado, vale 00 se há alíquota
 * e 40 (isenta) se não há. CST 20 e 60 exigem redução de base / ICMS-ST retido, que o {@link CteCabecalho} ainda não
 * guarda: recusados com 422 em vez de enviar tributação errada.</p>
 *
 * <p><b>DIFAL</b> ({@code ICMSUFFim}, regime normal, prestação interestadual a não contribuinte): base única igual à da
 * NF-e, 100% para a UF de término. Alíquota interestadual = a do ICMS do CT-e (4, 7 ou 12); alíquota interna e FCP da UF
 * de término vêm do CT-e, informados pelo operador. Nada é presumido: sem eles, 422.</p>
 *
 * <p><b>IBS/CBS</b> (NT 2026.005, em produção desde 14/12/2026): Simples Nacional (CRT 1) leva {@code IBSCBS/gTribSN}
 * sem {@code gIBSCBS} (rejeições 1100/1101); CRT 2 só {@code gCBSSN} (1103/1104); MEI (CRT 4) nada (1107). No regime
 * normal (CRT 3) leva {@code gIBSCBS} com CST 000 / cClassTrib 000001 e as alíquotas de
 * {@link CteCabecalho#getAliquotasIbsCbs()}; base = prestação − ICMS − DIFAL − FCP (PIS/COFINS não existem no CT-e do
 * ERP: pendência do contador). A partir de 2027 o {@code vTotDFe} soma IBS e CBS (NT 2026.004).</p>
 *
 * <p>No leiaute 4.00 o grupo rodoviário só leva o RNTRC (placa, lotação e data prevista deixaram de existir).
 * A chave é determinística (cCT deriva da data de emissão), então retransmitir um CT-e em {@code ERRO} gera a mesma chave.</p>
 */
@Component
public class CteDocumentoBuilder {

    /** UFs que não aceitam tomador "isento de inscrição" (indIEToma=2, rejeição 617): vai como não contribuinte. */
    private static final Set<String> UF_SEM_ISENTO =
            Set.of("AM", "BA", "CE", "GO", "MG", "MS", "MT", "PE", "PI", "PA", "RJ", "RN", "SE", "SP");
    private static final String ISENTO = "ISENTO";
    private static final String VERSAO_PROCESSO = "CactusERP 1.0";
    /** Exigido em homologação como xNome de remetente, destinatário, expedidor e recebedor (rejeição 646 e afins). */
    static final String NOME_HOMOLOGACAO = "CTE EMITIDO EM AMBIENTE DE HOMOLOGACAO - SEM VALOR FISCAL";

    private final CteSimplesNacionalProperties simplesNacional;
    private final FiscalProperties properties;

    public CteDocumentoBuilder(CteSimplesNacionalProperties simplesNacional, FiscalProperties properties) {
        this.simplesNacional = simplesNacional;
        this.properties = properties;
    }

    public CTeNota construir(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario, ClienteFiscalDTO transportadora) {
        return construir(cte, emitente, destinatario, transportadora, ParticipantesCte.NENHUM);
    }

    public CTeNota construir(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario, ClienteFiscalDTO transportadora,
                             ParticipantesCte participantes) {
        if (cte.getDataEmissao() == null) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO, "CT-e sem data de emissão");
        }
        EnderecoClienteDTO destino = enderecoDestino(destinatario);
        ZonedDateTime emissao = cte.getDataEmissao().atZone(DFConfig.getTimezoneSP().toZoneId());

        CTeNotaInfo info = new CTeNotaInfo();
        info.setVersao("4.00");
        Participante expedidor = participante(cte.getExpedidorClienteId(), participantes.expedidor(), "Expedidor");
        Participante recebedor = participante(cte.getRecebedorClienteId(), participantes.recebedor(), "Recebedor");
        info.setIdentificacao(identificacao(cte, emitente, destinatario, destino, emissao, expedidor, recebedor, participantes));
        info.setDadosComplementares(dadosComplementares(cte));
        info.setEmitente(emitente(emitente));
        info.setRemetente(remetente(emitente));
        info.setDestinatario(destinatario(destinatario, destino));
        if (expedidor != null) {
            info.setExpedidorCarga(expedidor(expedidor));
        }
        if (recebedor != null) {
            info.setRecebedorCarga(recebedor(recebedor));
        }
        info.setValorPrestacaoServico(valores(cte));
        boolean difal = validarDifal(cte, emitente, destinatario, participantes);
        info.setInformacoesRelativasImpostos(impostos(cte, emitente, emissao.getYear(), difal));
        info.setCteNormal(normal(cte, transportadora));
        responsavelTecnico(info);
        isentoDoTomador(cte, info);

        if (cte.getAmbiente() != AmbienteFiscal.PRODUCAO) {
            mascararNomes(info);
        }

        CTeNota nota = new CTeNota();
        nota.setCteNotaInfo(info);
        CTeGeraChave gerador = new CTeGeraChave(nota);
        info.getIdentificacao().setCodigoNumerico(gerador.geraCodigoRandomico());
        info.getIdentificacao().setDigitoVerificador(gerador.getDV());
        info.setIdentificador(gerador.getChaveAcesso());
        return nota;
    }

    private static void mascararNomes(CTeNotaInfo info) {
        info.getRemetente().setRazaoSocial(NOME_HOMOLOGACAO);
        info.getDestinatario().setRazaoSocial(NOME_HOMOLOGACAO);
        if (info.getExpedidorCarga() != null) {
            info.getExpedidorCarga().setRazaoSocial(NOME_HOMOLOGACAO);
        }
        if (info.getRecebedorCarga() != null) {
            info.getRecebedorCarga().setRazaoSocial(NOME_HOMOLOGACAO);
        }
    }

    private CTeNotaInfoIdentificacao identificacao(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario,
                                                   EnderecoClienteDTO destino, ZonedDateTime emissao,
                                                   Participante expedidor, Participante recebedor, ParticipantesCte participantes) {
        CTeNotaInfoIdentificacao ide = new CTeNotaInfoIdentificacao();
        ide.setCodigoUF(DFUnidadeFederativa.valueOfCodigo(emitente.uf()));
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
        // A prestação começa no expedidor e termina no recebedor quando eles existem.
        ide.setCodigoMunicipioInicio(String.valueOf(expedidor != null ? expedidor.endereco().codigoIbgeMunicipio() : emitente.codigoIbgeMunicipio()));
        ide.setDescricaoMunicipioInicio(expedidor != null ? expedidor.endereco().municipio() : emitente.municipio());
        ide.setSiglaUfInicio(expedidor != null ? expedidor.endereco().uf() : emitente.uf());
        EnderecoClienteDTO fim = recebedor != null ? recebedor.endereco() : destino;
        ide.setCodigoMunicipioFim(String.valueOf(fim.codigoIbgeMunicipio()));
        ide.setDescricaoMunicipioFim(fim.municipio());
        ide.setSiglaUfFim(fim.uf());
        ide.setRetira(CTRetirada.NAO);
        TipoTomadorCte tipo = cte.getTomador();
        if (tipo == TipoTomadorCte.OUTROS) {
            Participante outro = participante(cte.getTomadorClienteId(), participantes.tomador(), "Tomador");
            if (outro == null) {
                throw new BusinessException(FiscalErrorCode.CTE_PARTICIPANTE_INVALIDO, "Tomador 'outros' não informado");
            }
            ide.setIndIEToma(indicadorIe(outro.cadastro(), outro.endereco().uf()));
            ide.setTomadorServico4(toma4(outro));
            cfop(cte, ide, emitente, fim.uf());
            return ide;
        }
        Participante pagador = tipo == TipoTomadorCte.EXPEDIDOR ? expedidor : recebedor;
        if ((tipo == TipoTomadorCte.EXPEDIDOR || tipo == TipoTomadorCte.RECEBEDOR) && pagador == null) {
            throw new BusinessException(FiscalErrorCode.CTE_PARTICIPANTE_INVALIDO, "Tomador " + tipo + " sem o respectivo participante");
        }
        // REMETENTE é o próprio emitente (contribuinte); os demais seguem a IE do cadastro.
        ide.setIndIEToma(switch (tipo) {
            case REMETENTE -> CTIndicadorTomador.CONTRIBUINTE_ICMS;
            case DESTINATARIO -> indicadorIe(destinatario, destino.uf());
            default -> indicadorIe(pagador.cadastro(), pagador.endereco().uf());
        });
        CTeNotaInfoIdentificacaoTomadorServico3 toma = new CTeNotaInfoIdentificacaoTomadorServico3();
        toma.setTomadorServico(switch (tipo) {
            case REMETENTE -> CTTomadorServico.REMETENTE;
            case DESTINATARIO -> CTTomadorServico.DESTINATARIO;
            case EXPEDIDOR -> CTTomadorServico.EXPEDIDOR;
            default -> CTTomadorServico.RECEBEDOR;
        });
        ide.setTomadorServico3(toma);
        cfop(cte, ide, emitente, fim.uf());
        return ide;
    }

    private static CTIndicadorTomador indicadorIe(ClienteFiscalDTO cliente, String uf) {
        String ie = cliente.inscricaoEstadual();
        if (!temTexto(ie) || isento(ie) && UF_SEM_ISENTO.contains(uf)) {
            return CTIndicadorTomador.NAO_CONTRIBUINTE;
        }
        return isento(ie) ? CTIndicadorTomador.CONTRIBUINTE_ISENTO : CTIndicadorTomador.CONTRIBUINTE_ICMS;
    }

    private static boolean isento(String ie) {
        return ie != null && ISENTO.equalsIgnoreCase(ie.strip());
    }

    /** indIEToma=2 exige o literal ISENTO na IE de quem é o tomador (rejeição 482). */
    private static void isentoDoTomador(CteCabecalho cte, CTeNotaInfo info) {
        if (info.getIdentificacao().getIndIEToma() != CTIndicadorTomador.CONTRIBUINTE_ISENTO) {
            return;
        }
        switch (cte.getTomador()) {
            case DESTINATARIO -> info.getDestinatario().setInscricaoEstadual(ISENTO);
            case EXPEDIDOR -> info.getExpedidorCarga().setInscricaoEstadual(ISENTO);
            case RECEBEDOR -> info.getRecebedorCarga().setInscricaoEstadual(ISENTO);
            case OUTROS -> info.getIdentificacao().getTomadorServico4().setInscricaoEstadual(ISENTO);
            case REMETENTE -> { }
        }
    }

    /**
     * CFOP coerente com o trajeto (rejeições 519/524/908): 6xxx quando muda de UF; x932 quando a prestação começa fora
     * da UF do emitente; x357 para tomador não contribuinte; senão x353. Um CFOP gravado no CT-e prevalece.
     */
    private static void cfop(CteCabecalho cte, CTeNotaInfoIdentificacao ide, EmpresaFiscalDTO emitente, String ufFim) {
        String ufInicio = ide.getSiglaUfInicio();
        boolean naoContribuinte = ide.getIndIEToma() == CTIndicadorTomador.NAO_CONTRIBUINTE;
        if (temTexto(cte.getCfop())) {
            ide.setCfop(cte.getCfop());
            return;
        }
        String sufixo = !emitente.uf().equals(ufInicio) ? "932" : naoContribuinte ? "357" : "353";
        ide.setCfop((ufInicio.equals(ufFim) ? "5" : "6") + sufixo);
    }

    private record Participante(ClienteFiscalDTO cadastro, EnderecoClienteDTO endereco, String documento, String ie) {
    }

    /** {@code null} se o CT-e não tem o participante; cadastro incompleto é recusado, nada é presumido. */
    private static Participante participante(Long id, ClienteFiscalDTO cadastro, String papel) {
        if (id == null) {
            return null;
        }
        EnderecoClienteDTO e = cadastro == null || cadastro.enderecos() == null || cadastro.enderecos().isEmpty() ? null : cadastro.enderecos().get(0);
        String documento = cadastro == null ? null : digitos(cadastro.documento());
        if (e == null || e.codigoIbgeMunicipio() == null || !temTexto(e.uf()) || !temTexto(e.logradouro()) || !temTexto(e.bairro())
                || !temTexto(e.municipio()) || !temTexto(cadastro.nome())
                || documento == null || (documento.length() != 11 && documento.length() != 14)) {
            throw new BusinessException(FiscalErrorCode.CTE_PARTICIPANTE_INVALIDO,
                    papel + " do CT-e sem nome, CNPJ/CPF ou endereço completo com município IBGE");
        }
        String ie = temTexto(cadastro.inscricaoEstadual()) && !isento(cadastro.inscricaoEstadual())
                ? digitos(cadastro.inscricaoEstadual()) : null;
        return new Participante(cadastro, e, documento, ie);
    }

    private static CTeNotaEndereco endereco(EnderecoClienteDTO e) {
        CTeNotaEndereco endereco = new CTeNotaEndereco();
        endereco.setLogradouro(e.logradouro());
        endereco.setNumero(temTexto(e.numero()) ? e.numero() : "S/N");
        endereco.setBairro(e.bairro());
        endereco.setCodigoMunicipio(String.valueOf(e.codigoIbgeMunicipio()));
        endereco.setDescricaoMunicipio(e.municipio());
        if (temTexto(e.cep())) {
            endereco.setCep(digitos(e.cep()));
        }
        endereco.setSiglaUF(e.uf());
        return endereco;
    }

    private static CTeNotaInfoExpedidorCarga expedidor(Participante p) {
        CTeNotaInfoExpedidorCarga x = new CTeNotaInfoExpedidorCarga();
        if (p.documento().length() == 14) {
            x.setCnpj(p.documento());
        } else {
            x.setCpf(p.documento());
        }
        if (p.ie() != null) {
            x.setInscricaoEstadual(p.ie());
        }
        x.setRazaoSocial(p.cadastro().nome());
        x.setEndereco(endereco(p.endereco()));
        return x;
    }

    private static CTeNotaInfoRecebedorCarga recebedor(Participante p) {
        CTeNotaInfoRecebedorCarga x = new CTeNotaInfoRecebedorCarga();
        if (p.documento().length() == 14) {
            x.setCnpj(p.documento());
        } else {
            x.setCpf(p.documento());
        }
        if (p.ie() != null) {
            x.setInscricaoEstadual(p.ie());
        }
        x.setRazaoSocial(p.cadastro().nome());
        x.setEndereco(endereco(p.endereco()));
        return x;
    }

    private static CTeNotaInfoIdentificacaoTomadorServico4 toma4(Participante p) {
        CTeNotaInfoIdentificacaoTomadorServico4 x = new CTeNotaInfoIdentificacaoTomadorServico4();
        x.setTomadorServico(CTTomadorServico.OUTROS);
        if (p.documento().length() == 14) {
            x.setCnpj(p.documento());
        } else {
            x.setCpf(p.documento());
        }
        if (p.ie() != null) {
            x.setInscricaoEstadual(p.ie());
        }
        x.setRazaoSocial(p.cadastro().nome());
        x.setEnderTomadorServico(endereco(p.endereco()));
        return x;
    }

    /** Fatura e duplicatas (cobr). */
    private static CTeNotaInfoCTeNormalCobranca cobranca(CteCabecalho cte) {
        if (cte.getFaturaNumero() == null) {
            return null;
        }
        BigDecimal desconto = cte.getFaturaValorDesconto() != null ? cte.getFaturaValorDesconto() : BigDecimal.ZERO;
        var fatura = new CTeNotaInfoCTeNormalCobrancaFatura();
        fatura.setNumero(cte.getFaturaNumero());
        fatura.setValorOriginal(escala(cte.getFaturaValorOriginal(), 2));
        if (desconto.signum() > 0) { // TDec_1302Opc não aceita 0.00
            fatura.setValorDesconto(escala(desconto, 2));
        }
        fatura.setValorLiquido(escala(cte.getFaturaValorOriginal().subtract(desconto), 2));
        List<CTeNotaInfoCTeNormalCobrancaDuplicata> duplicatas = new ArrayList<>();
        for (CteDuplicata d : cte.getDuplicatas()) {
            var dup = new CTeNotaInfoCTeNormalCobrancaDuplicata();
            dup.setNumero(d.getNumero());
            dup.setDataVencimento(d.getDataVencimento());
            dup.setValor(escala(d.getValor(), 2));
            duplicatas.add(dup);
        }
        var cobranca = new CTeNotaInfoCTeNormalCobranca();
        cobranca.setFatura(fatura);
        cobranca.setDuplicata(duplicatas);
        return cobranca;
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
        if (temTexto(cliente.inscricaoEstadual()) && !isento(cliente.inscricaoEstadual())) {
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

    /**
     * Diz se o CT-e recolhe DIFAL e, se recolhe, confere os dados exigidos (422). Usado também na geração, para o
     * rascunho não nascer sem poder ser emitido. UF ou cadastro ausente: {@code false} (a montagem recusa depois).
     */
    public static boolean validarDifal(CteCabecalho cte, EmpresaFiscalDTO emitente, ClienteFiscalDTO destinatario,
                                       ParticipantesCte participantes) {
        if (simplesNacional(emitente)) { // Simples não recolhe DIFAL (STF ADI 5464)
            return false;
        }
        String ufInicio = cte.getExpedidorClienteId() != null ? uf(participantes.expedidor()) : emitente.uf();
        String ufFim = uf(cte.getRecebedorClienteId() != null ? participantes.recebedor() : destinatario);
        if (ufInicio == null || ufFim == null || ufInicio.equals(ufFim)) {
            return false;
        }
        ClienteFiscalDTO tomador = switch (cte.getTomador()) {
            case REMETENTE -> null; // o próprio emitente, contribuinte
            case DESTINATARIO -> destinatario;
            case EXPEDIDOR -> participantes.expedidor();
            case RECEBEDOR -> participantes.recebedor();
            case OUTROS -> participantes.tomador();
        };
        if (uf(tomador) == null || indicadorIe(tomador, uf(tomador)) != CTIndicadorTomador.NAO_CONTRIBUINTE) {
            return false;
        }
        String cst = cte.getCst();
        if ("40".equals(cst) || "41".equals(cst) || "51".equals(cst)) {
            return false;
        }
        BigDecimal inter = cte.getAliquotaIcms();
        BigDecimal interna = cte.getAliquotaInternaUfFim();
        BigDecimal fcp = cte.getPercentualFcpUfFim();
        String falta = cst != null && !"00".equals(cst) ? "CST 00 (informado: " + cst + ")"
                : inter == null || Stream.of("4", "7", "12").noneMatch(v -> new BigDecimal(v).compareTo(inter) == 0)
                        ? "a alíquota interestadual do ICMS (4, 7 ou 12%)"
                : interna == null || interna.compareTo(inter) < 0 || interna.compareTo(BigDecimal.valueOf(100)) >= 0
                        ? "a alíquota interna da UF " + ufFim + " (não menor que a interestadual)"
                : fcp == null || fcp.signum() < 0 || fcp.compareTo(BigDecimal.TEN) > 0
                        ? "o percentual de FCP da UF " + ufFim + " (0 se não houver)" : null;
        if (falta != null) {
            throw new BusinessException(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA,
                    "CT-e interestadual para não contribuinte (DIFAL): informe " + falta);
        }
        return true;
    }

    private static String uf(ClienteFiscalDTO cliente) {
        return cliente == null || cliente.enderecos() == null || cliente.enderecos().isEmpty() ? null : cliente.enderecos().get(0).uf();
    }

    private CTeNotaInfoInformacoesRelativasImpostos impostos(CteCabecalho cte, EmpresaFiscalDTO emitente, int ano, boolean difal) {
        BigDecimal icmsDestacado = BigDecimal.ZERO;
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
                    icmsDestacado = escala(cte.getValorIcms(), 2);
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
                    icmsDestacado = escala(cte.getValorIcms(), 2);
                    icms.setIcms90(g);
                }
                default -> throw new BusinessException(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA,
                        "CST " + cst + " do ICMS do CT-e ainda não é suportado (use 00, 40, 41, 51 ou 90)");
            }
        }
        CTeNotaInfoInformacoesRelativasImpostos imp = new CTeNotaInfoInformacoesRelativasImpostos();
        imp.setIcms(icms);
        BigDecimal total = escala(cte.getValorTotalServico(), 2);
        BigDecimal partilha = BigDecimal.ZERO;
        if (difal) {
            var grupo = difal(cte);
            imp.setIcmsPartilha(grupo.grupo());
            partilha = grupo.total();
        }
        if (regimeNormal(emitente)) {
            var ibsCbs = ibsCbsRegimeNormal(cte, total.subtract(icmsDestacado).subtract(partilha).max(BigDecimal.ZERO));
            imp.setIbsCbs(ibsCbs.grupo());
            if (ano >= 2027) { // em 2026 o total não soma IBS e CBS
                total = total.add(ibsCbs.total());
            }
        } else {
            imp.setIbsCbs(ibsCbsSimplesNacional(cte, emitente));
        }
        // Sem a tag a SEFAZ compara vRec com zero (rejeição 531).
        imp.setVTotDFe(total);
        return imp;
    }

    private record Grupo<T>(T grupo, BigDecimal total) {
    }

    private static Grupo<CTeNotaInfoInformacoesRelativasImpostosICMSPartilha> difal(CteCabecalho cte) {
        BigDecimal base = escala(cte.getValorTotalServico(), 2);
        BigDecimal inter = escala(cte.getAliquotaIcms(), 2);
        BigDecimal interna = escala(cte.getAliquotaInternaUfFim(), 2);
        BigDecimal pFcp = escala(cte.getPercentualFcpUfFim(), 2);
        BigDecimal valor = percentual(base, interna.subtract(inter));
        BigDecimal fcp = percentual(base, pFcp);
        var g = new CTeNotaInfoInformacoesRelativasImpostosICMSPartilha();
        g.setBcICMS(base);
        g.setAliquotaFCP(pFcp);
        g.setAliquotaInterna(interna);
        g.setAliquotaInterestadual(inter);
        g.setValorFCP(fcp);
        g.setValorUfDestino(valor);
        g.setValorUf(BigDecimal.ZERO.setScale(2)); // partilha com a UF de início encerrada em 2019
        return new Grupo<>(g, valor.add(fcp));
    }

    private static Grupo<CTeNotaInfoInformacoesRelativasImpostosIBSCBS> ibsCbsRegimeNormal(CteCabecalho cte, BigDecimal base) {
        AliquotaIbsCbsDTO a = cte.getAliquotasIbsCbs();
        if (a == null) {
            throw new BusinessException(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA, "CT-e sem as alíquotas de IBS/CBS do ano de emissão");
        }
        var uf = new CTeNotaInfoInformacoesRelativasImpostosIBSCBS.TCIBS.GIBSUF();
        uf.setPIBSUF(escala(a.aliquotaIbsUf(), 4));
        uf.setVIBSUF(percentual(base, a.aliquotaIbsUf()));
        var mun = new CTeNotaInfoInformacoesRelativasImpostosIBSCBS.TCIBS.GIBSMun();
        mun.setPIBSMun(escala(a.aliquotaIbsMunicipio(), 4));
        mun.setVIBSMun(percentual(base, a.aliquotaIbsMunicipio()));
        var cbs = new CTeNotaInfoInformacoesRelativasImpostosIBSCBS.TCIBS.GCBS();
        cbs.setPCBS(escala(a.aliquotaCbs(), 4));
        cbs.setVCBS(percentual(base, a.aliquotaCbs()));
        BigDecimal valorUf = percentual(base, a.aliquotaIbsUf());
        BigDecimal valorMun = percentual(base, a.aliquotaIbsMunicipio());
        var g = new CTeNotaInfoInformacoesRelativasImpostosIBSCBS.TCIBS();
        g.setVBC(base);
        g.setGIBSUF(uf);
        g.setGIBSMun(mun);
        g.setvIBS(valorUf.add(valorMun));
        g.setGCBS(cbs);
        var grupo = new CTeNotaInfoInformacoesRelativasImpostosIBSCBS();
        grupo.setCST("000");
        grupo.setCClassTrib("000001");
        grupo.setGIBSCBS(g);
        return new Grupo<>(grupo, valorUf.add(valorMun).add(percentual(base, a.aliquotaCbs())));
    }

    private static boolean regimeNormal(EmpresaFiscalDTO emitente) {
        return emitente.crt() == null || "3".equals(emitente.crt());
    }

    private CTeNotaInfoInformacoesRelativasImpostosIBSCBS ibsCbsSimplesNacional(CteCabecalho cte, EmpresaFiscalDTO emitente) {
        boolean excessoSublimite = "2".equals(emitente.crt());
        if (!"1".equals(emitente.crt()) && !excessoSublimite) {
            return null;
        }
        var trib = new CTeTTribSN();
        BigDecimal base = escala(cte.getValorTotalServico(), 2);
        if (!excessoSublimite) {
            BigDecimal aliquota = aliquotaSn(cte, simplesNacional.percentualIbs(), "IBS");
            var ibs = new CTeTTribSNIBS();
            ibs.setPIBSSN(aliquota);
            ibs.setVIBSSN(percentual(base, aliquota));
            trib.setGIBSSN(ibs);
        }
        BigDecimal aliquota = aliquotaSn(cte, simplesNacional.percentualCbs(), "CBS");
        var cbs = new CTeTTribSNCBS();
        cbs.setPCBSSN(aliquota);
        cbs.setVCBSSN(percentual(base, aliquota));
        trib.setGCBSSN(cbs);

        var grupo = new CTeNotaInfoInformacoesRelativasImpostosIBSCBS();
        grupo.setCST("000");
        grupo.setCClassTrib("000001");
        grupo.setGTribSN(trib);
        return grupo;
    }

    private static BigDecimal aliquotaSn(CteCabecalho cte, BigDecimal configurada, String tributo) {
        if (configurada == null && cte.getAmbiente() == AmbienteFiscal.PRODUCAO) {
            throw new BusinessException(FiscalErrorCode.TRIBUTACAO_ITEM_NAO_SUPORTADA,
                    "Alíquota do " + tributo + " do Simples Nacional não configurada (cactus.fiscal.cte.simples-nacional)");
        }
        return escala(configurada, 4);
    }

    private static BigDecimal percentual(BigDecimal base, BigDecimal aliquota) {
        return base.multiply(aliquota).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private void responsavelTecnico(CTeNotaInfo info) {
        FiscalProperties.ResponsavelTecnico r = properties.responsavelTecnico();
        if (r == null || !temTexto(r.cnpj())) {
            return;
        }
        var resp = new CTeNotaInfoResponsavelTecnico();
        resp.setCnpj(digitos(r.cnpj()));
        resp.setContatoNome(r.contato());
        resp.setEmail(r.email());
        resp.setTelefone(digitos(r.telefone()));
        info.setInformacaoResposavelTecnico(resp);
    }

    private CTeNotaInfoCTeNormal normal(CteCabecalho cte, ClienteFiscalDTO transportadora) {
        List<CTeNotaInfoCTeNormalInfoCargaInformacoesQuantidadeCarga> quantidades = new ArrayList<>();
        if (cte.getPesoBruto() != null) {
            quantidades.add(quantidade(CTUnidadeMedida.KG, "PESO BRUTO", cte.getPesoBruto()));
        }
        if (cte.getQuantidadeVolume() != null) {
            quantidades.add(quantidade(CTUnidadeMedida.UNIDADE, "VOLUMES", cte.getQuantidadeVolume()));
        }
        if (quantidades.isEmpty()) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO,
                    "CT-e sem peso bruto nem quantidade de volumes: informe no frete da venda");
        }
        CTeNotaInfoCTeNormalInfoCarga carga = new CTeNotaInfoCTeNormalInfoCarga();
        carga.setValorTotalCarga(escala(cte.getValorTotalCarga(), 2));
        carga.setDescricaoProdutoPredominante(cte.getProdutoPredominante());
        carga.setInformacoesQuantidadeCarga(quantidades);

        CTeNotaInfoCTeNormalInfoModalRodoviario rodo = new CTeNotaInfoCTeNormalInfoModalRodoviario();
        String rntrc = temTexto(cte.getRntrc()) ? cte.getRntrc() : (transportadora != null ? transportadora.rntrc() : null);
        if (rntrc == null || !rntrc.matches("\\d{8}|ISENTO")) {
            throw new BusinessException(FiscalErrorCode.DOCUMENTO_FISCAL_INVALIDO,
                    "CT-e sem RNTRC válido (8 dígitos): informe no cadastro da transportadora");
        }
        rodo.setRntrc(rntrc);
        CTeNotaInfoCTeNormalInfoModal modal = new CTeNotaInfoCTeNormalInfoModal();
        modal.setVersao("4.00");
        modal.setRodoviario(rodo);

        CTeNotaInfoCTeNormal normal = new CTeNotaInfoCTeNormal();
        normal.setInfoCarga(carga);
        normal.setInfoDocumentos(documentos(cte));
        normal.setInfoModal(modal);
        normal.setCobranca(cobranca(cte));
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
