package br.com.cactusdigital.erp.fiscal.service;

import br.com.cactusdigital.erp.fiscal.dto.OrientacaoSefaz;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catálogo dos cStat mais comuns de NF-e/NFC-e (Manual de Orientação do Contribuinte). Só traz descrição oficial dos
 * códigos conhecidos com segurança; os demais caem na orientação genérica por faixa de código (sem inventar texto).
 * Somente leitura: nunca altera a situação gravada na nota.
 */
public final class CatalogoRejeicoesSefaz {

    public static final String SUCESSO = "SUCESSO";
    public static final String CORRIGIR_DADOS = "CORRIGIR_DADOS";
    public static final String AGUARDAR = "AGUARDAR";
    public static final String CONTINGENCIA = "CONTINGENCIA";
    public static final String DEFINITIVA = "DEFINITIVA";

    private static final Map<String, OrientacaoSefaz> CATALOGO;

    static {
        Map<String, OrientacaoSefaz> m = new LinkedHashMap<>();
        add(m, "100", "Autorizado o uso da NF-e", SUCESSO, "Nota autorizada pela SEFAZ.", "Nada a fazer; guarde o XML e entregue o DANFE.", false);
        add(m, "101", "Cancelamento de NF-e homologado", SUCESSO, "Cancelamento aceito pela SEFAZ.", "Nada a fazer; a nota está cancelada.", false);
        add(m, "102", "Inutilização de número homologado", SUCESSO, "Numeração inutilizada com sucesso.", "Nada a fazer; os números não podem ser reutilizados.", false);
        add(m, "103", "Lote recebido com sucesso", SUCESSO, "Lote recebido; ainda será processado.", "Aguarde e consulte o recibo.", false);
        add(m, "104", "Lote processado", SUCESSO, "Lote processado pela SEFAZ.", "Veja o resultado de cada nota do lote.", false);
        add(m, "105", "Lote em processamento", AGUARDAR, "A SEFAZ ainda está processando o lote.", "Aguarde alguns segundos e consulte o recibo de novo.", true);
        add(m, "106", "Lote não localizado", CORRIGIR_DADOS, "A SEFAZ não encontrou o lote informado.", "Consulte a nota pela chave de acesso antes de reenviar.", true);
        add(m, "107", "Serviço em Operação", SUCESSO, "SEFAZ disponível.", "Nada a fazer.", false);
        add(m, "108", "Serviço Paralisado Momentaneamente (curto prazo)", AGUARDAR, "A SEFAZ está fora do ar por pouco tempo.", "Aguarde e tente de novo; se persistir, considere contingência.", true);
        add(m, "109", "Serviço Paralisado sem Previsão", CONTINGENCIA, "A SEFAZ está fora do ar sem previsão de volta.", "Avalie emitir em contingência conforme a regra da UF.", true);
        add(m, "110", "Uso Denegado", DEFINITIVA, "A SEFAZ denegou o uso da nota (irregularidade fiscal do emitente ou destinatário).", "A nota não pode ser corrigida: regularize a situação fiscal e emita outra com nova numeração.", false);
        add(m, "135", "Evento registrado e vinculado a NF-e", SUCESSO, "Evento (cancelamento, carta de correção etc.) aceito.", "Nada a fazer.", false);
        add(m, "136", "Evento registrado, mas não vinculado a NF-e", AGUARDAR, "Evento registrado, mas a nota ainda não estava na base.", "Consulte a nota pela chave e confirme o vínculo.", true);
        add(m, "150", "Autorizado o uso da NF-e, autorização fora de prazo", SUCESSO, "Nota autorizada, porém fora do prazo.", "Nada a fazer; confira com o contador se há multa.", false);
        add(m, "151", "Cancelamento de NF-e homologado fora de prazo", SUCESSO, "Cancelamento aceito, porém fora do prazo.", "Nada a fazer; confira com o contador.", false);
        add(m, "155", "Cancelamento homologado fora de prazo", SUCESSO, "Cancelamento aceito fora do prazo da UF.", "Nada a fazer; se for recusado em outra UF, use devolução ou NF complementar.", false);
        add(m, "204", "Duplicidade de NF-e", AGUARDAR, "Esta NF-e já foi enviada à SEFAZ.", "Não emita outra: consulte a nota pela chave de acesso e reconcilie o protocolo (a emissão é idempotente).", true);
        add(m, "205", "NF-e está denegada na base de dados da SEFAZ", DEFINITIVA, "A nota consta como denegada.", "Emita nova nota com outra numeração depois de regularizar a pendência fiscal.", false);
        add(m, "206", "NF-e já está inutilizada na Base de dados da SEFAZ", DEFINITIVA, "O número já foi inutilizado.", "Use outro número; um número inutilizado não volta a ser usado.", false);
        add(m, "207", "CNPJ do emitente inválido", CORRIGIR_DADOS, "O CNPJ do emitente não é válido.", "Corrija o CNPJ no cadastro da empresa.", true);
        add(m, "208", "CNPJ do destinatário inválido", CORRIGIR_DADOS, "O CNPJ do destinatário não é válido.", "Corrija o CNPJ no cadastro do cliente.", true);
        add(m, "209", "IE do emitente inválida", CORRIGIR_DADOS, "A inscrição estadual do emitente é inválida.", "Corrija a IE no cadastro da empresa.", true);
        add(m, "210", "IE do destinatário inválida", CORRIGIR_DADOS, "A inscrição estadual do destinatário é inválida.", "Corrija a IE no cadastro do cliente (ou informe como isento/não contribuinte).", true);
        add(m, "213", "CNPJ-Base do Emitente difere do CNPJ-Base do Certificado Digital", CORRIGIR_DADOS, "O certificado digital não pertence ao CNPJ (raiz) do emitente.", "Use o certificado da empresa emitente.", true);
        add(m, "215", "Falha no schema XML", CORRIGIR_DADOS, "O XML da nota não está no leiaute da SEFAZ.", "Veja o xMotivo para achar o campo com problema e corrija o cadastro.", true);
        add(m, "225", "Falha no Schema XML da NFe", CORRIGIR_DADOS, "O XML da nota não está no leiaute da SEFAZ.", "Veja o xMotivo para achar o campo com problema e corrija o cadastro.", true);
        add(m, "226", "Código da UF do Emitente diverge da UF autorizadora", CORRIGIR_DADOS, "A UF do emitente não é a da SEFAZ que recebeu a nota.", "Confira a UF da empresa e o ambiente/UF de envio.", true);
        add(m, "227", "Erro na Chave de Acesso - Campo ID", CORRIGIR_DADOS, "A chave de acesso não bate com os dados da nota.", "Gere a nota de novo; se repetir, acione o suporte.", true);
        add(m, "228", "Data de Emissão muito atrasada", CORRIGIR_DADOS, "A data de emissão passou do limite aceito.", "Emita com a data atual.", true);
        add(m, "229", "IE do emitente não informada", CORRIGIR_DADOS, "Falta a inscrição estadual do emitente.", "Preencha a IE no cadastro da empresa.", true);
        add(m, "230", "IE do emitente não cadastrada", CORRIGIR_DADOS, "A IE do emitente não existe na base da SEFAZ.", "Confira a IE no cadastro da empresa.", true);
        add(m, "231", "IE do emitente não vinculada ao CNPJ", CORRIGIR_DADOS, "A IE do emitente não pertence a este CNPJ.", "Confira CNPJ e IE no cadastro da empresa.", true);
        add(m, "232", "IE do destinatário não informada", CORRIGIR_DADOS, "Falta a IE do destinatário contribuinte.", "Preencha a IE no cadastro do cliente ou ajuste o indicador de IE.", true);
        add(m, "233", "IE do destinatário não cadastrada", CORRIGIR_DADOS, "A IE do destinatário não existe na base da SEFAZ.", "Confira a IE no cadastro do cliente.", true);
        add(m, "234", "IE do destinatário não vinculada ao CNPJ", CORRIGIR_DADOS, "A IE do destinatário não pertence a este CNPJ.", "Confira CNPJ e IE no cadastro do cliente.", true);
        add(m, "235", "Inscrição SUFRAMA inválida", CORRIGIR_DADOS, "A inscrição SUFRAMA informada é inválida.", "Corrija ou remova a inscrição SUFRAMA do cliente.", true);
        add(m, "236", "Chave de Acesso com dígito verificador inválido", CORRIGIR_DADOS, "A chave de acesso tem dígito verificador errado.", "Gere a nota de novo; se repetir, acione o suporte.", true);
        add(m, "238", "Cabeçalho - Versão do arquivo XML superior a Versão vigente", CORRIGIR_DADOS, "A versão do leiaute enviada é mais nova que a vigente.", "Ajuste a versão do leiaute na configuração fiscal.", true);
        add(m, "239", "Cabeçalho - Versão do arquivo XML não suportada", CORRIGIR_DADOS, "A SEFAZ não aceita a versão do leiaute enviada.", "Ajuste a versão do leiaute na configuração fiscal.", true);
        add(m, "242", "Cabeçalho - Falha no Schema XML", CORRIGIR_DADOS, "O cabeçalho do envio está fora do leiaute.", "Acione o suporte com o xMotivo.", true);
        add(m, "253", "Dígito Verificador da chave de acesso composta inválido", CORRIGIR_DADOS, "A chave de acesso tem dígito verificador errado.", "Gere a nota de novo; se repetir, acione o suporte.", true);
        add(m, "254", "NF-e complementar não possui NF referenciada", CORRIGIR_DADOS, "Nota complementar sem a nota original referenciada.", "Informe a chave da nota que está sendo complementada.", true);
        add(m, "255", "NF-e complementar possui mais de uma NF referenciada", CORRIGIR_DADOS, "Nota complementar com mais de uma nota referenciada.", "Referencie apenas uma nota.", true);
        add(m, "256", "Uma NF-e da faixa já está inutilizada na Base de dados da SEFAZ", DEFINITIVA, "Algum número da faixa já foi inutilizado.", "Inutilize apenas os números ainda não inutilizados.", false);
        add(m, "257", "Solicitante não habilitado para emissão da NF-e", CORRIGIR_DADOS, "O contribuinte não está habilitado a emitir NF-e.", "Regularize o credenciamento na SEFAZ da UF.", false);
        add(m, "258", "CNPJ da consulta inválido", CORRIGIR_DADOS, "O CNPJ usado na consulta é inválido.", "Corrija o CNPJ informado.", true);
        add(m, "259", "CNPJ da consulta não cadastrado como contribuinte na UF", CORRIGIR_DADOS, "O CNPJ não é contribuinte da UF consultada.", "Confira o CNPJ e a UF.", false);
        add(m, "280", "Certificado Transmissor inválido", CORRIGIR_DADOS, "O certificado digital não é aceito pela SEFAZ.", "Verifique o certificado instalado/selecionado.", true);
        add(m, "281", "Certificado Transmissor Data Validade", CORRIGIR_DADOS, "O certificado digital está vencido.", "Renove o certificado.", true);
        add(m, "283", "Certificado Transmissor - erro Cadeia de Certificação", CORRIGIR_DADOS, "A cadeia de certificação do certificado não é reconhecida.", "Instale a cadeia de certificados ICP-Brasil/SEFAZ do ambiente.", true);
        add(m, "284", "Certificado Transmissor revogado", CORRIGIR_DADOS, "O certificado foi revogado.", "Use outro certificado válido.", true);
        add(m, "297", "Assinatura difere do calculado", CORRIGIR_DADOS, "A assinatura digital do XML não confere.", "Gere e assine a nota de novo; se repetir, acione o suporte.", true);
        add(m, "301", "Uso Denegado: Irregularidade fiscal do emitente", DEFINITIVA, "A SEFAZ denegou: irregularidade fiscal do emitente.", "Regularize a situação fiscal e emita outra nota com nova numeração.", false);
        add(m, "302", "Uso Denegado: Irregularidade fiscal do destinatário", DEFINITIVA, "A SEFAZ denegou: irregularidade fiscal do destinatário.", "Regularize a situação do destinatário e emita outra nota com nova numeração.", false);
        add(m, "539", "Duplicidade de NF-e, com diferença na Chave de Acesso", CORRIGIR_DADOS, "Já existe nota com esse número, série e emitente, mas com outra chave.", "Consulte a nota existente; use outro número se for nota diferente.", false);
        add(m, "656", "Consumo Indevido", AGUARDAR, "Muitas consultas em pouco tempo: o serviço bloqueou novas consultas.", "Aguarde cerca de uma hora antes de consultar de novo.", true);
        add(m, "999", "Erro não catalogado", AGUARDAR, "Erro interno não catalogado na SEFAZ.", "Tente de novo mais tarde; se repetir, acione o suporte.", true);
        // Códigos citados nos cenários de homologação, sem texto oficial seguro: só a categoria genérica.
        for (String c : List.of("246", "260", "261", "395", "464")) {
            m.put(c, new OrientacaoSefaz(c, null, CORRIGIR_DADOS,
                    "Rejeição da SEFAZ (cStat " + c + "): dado da nota ou da configuração fiscal precisa de correção.",
                    "Leia o xMotivo devolvido pela SEFAZ, corrija o dado indicado e reenvie.", true));
        }
        CATALOGO = Collections.unmodifiableMap(m);
    }

    private CatalogoRejeicoesSefaz() {
    }

    private static void add(Map<String, OrientacaoSefaz> m, String codigo, String oficial, String categoria, String mensagem, String acao, boolean reprocessavel) {
        m.put(codigo, new OrientacaoSefaz(codigo, oficial, categoria, mensagem, acao, reprocessavel));
    }

    public static List<OrientacaoSefaz> todos() {
        return List.copyOf(CATALOGO.values());
    }

    public static OrientacaoSefaz buscar(String codigo) {
        return codigo == null ? null : CATALOGO.get(codigo.trim());
    }

    /**
     * Orientação para o cStat; {@code null} sem código. Código fora do catálogo recebe orientação genérica pela faixa
     * (1xx informativo, 3xx denegação, demais rejeição) — sem descrição oficial.
     */
    public static OrientacaoSefaz orientar(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return null;
        }
        String c = codigo.trim();
        OrientacaoSefaz conhecida = CATALOGO.get(c);
        if (conhecida != null) {
            return conhecida;
        }
        if (c.startsWith("3")) {
            return new OrientacaoSefaz(c, null, DEFINITIVA, "A SEFAZ denegou o uso (cStat " + c + ").",
                    "Leia o xMotivo, regularize a pendência fiscal e emita outra nota com nova numeração.", false);
        }
        if (c.startsWith("1")) {
            return new OrientacaoSefaz(c, null, AGUARDAR, "Retorno informativo da SEFAZ (cStat " + c + ").",
                    "Leia o xMotivo e consulte a nota pela chave de acesso se houver dúvida.", false);
        }
        return new OrientacaoSefaz(c, null, CORRIGIR_DADOS, "Rejeição da SEFAZ (cStat " + c + ") fora do catálogo.",
                "Leia o xMotivo devolvido pela SEFAZ, corrija o dado indicado e reenvie.", true);
    }
}
