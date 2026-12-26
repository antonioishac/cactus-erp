package br.com.cactusdigital.erp.fiscal.sefaz;

import br.com.cactusdigital.erp.fiscal.client.dto.ClienteFiscalDTO;

/** Cadastros dos participantes opcionais do CT-e; {@code null} quando o CT-e não os tem. */
public record ParticipantesCte(ClienteFiscalDTO expedidor, ClienteFiscalDTO recebedor, ClienteFiscalDTO tomador) {

    public static final ParticipantesCte NENHUM = new ParticipantesCte(null, null, null);
}
