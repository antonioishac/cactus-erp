package br.com.cactusdigital.erp.fiscal.dto;

import java.time.Instant;

/**
 * @param codigoStatus cStat do último lote (138 com documentos, 137 sem, 656 consumo indevido...).
 * @param documentosRecebidos quantos documentos a SEFAZ entregou.
 * @param documentosNovos quantos ainda não existiam aqui (os demais eram repetidos e foram ignorados).
 * @param proximaConsultaApos nulo quando ainda há NSU a consumir; caso contrário, nenhuma consulta antes deste instante.
 */
public record ConsultaDfeResponse(
        String codigoStatus,
        String motivo,
        int lotesConsultados,
        int documentosRecebidos,
        int documentosNovos,
        String ultimoNsu,
        String maximoNsu,
        Instant proximaConsultaApos) {
}
