"""Roteiro HML-CTE-01/02 e HML-MDFE-01: emitir, cancelar e encerrar CT-e / MDF-e SOMENTE em homologação (tpAmb=2).

Regras:
- Só fala com localhost (usa o mesmo `chamar` do seed_empresa_teste.py); o host não é configurável.
- Antes de qualquer ação confere que o documento E a configuração fiscal da empresa estão em HOMOLOGACAO.
- Não lê certificado, .pfx nem senha de certificado: quem assina é o fiscal-service já no ar (ver subir-fiscal-a1.ps1).
- Sem --executar só consulta (GET). Login: CACTUS_HML_USUARIO e CACTUS_HML_SENHA_ARQUIVO (usuário local do ERP).

Roteiro (os rascunhos são gerados na tela do ERP ou pela API: CT-e a partir de venda confirmada com frete):
    1. CT-e:  cte <id> emitir            -> AUTORIZADA (HML-CTE-01)
    2. CT-e:  cte <id> cancelar          -> CANCELADA  (HML-CTE-02; usar um CT-e fora de MDF-e)
    3. MDF-e: mdfe <id> emitir           -> AUTORIZADA (outro CT-e autorizado, gerar o MDF-e com ele)
    4. MDF-e: mdfe <id> encerrar         -> ENCERRADA  (HML-MDFE-01)
    5. MDF-e: mdfe <id> cancelar         -> CANCELADA  (outro MDF-e, até 24h, sem encerrar)

Uso:
    python tools/homologacao/testar_cte_mdfe.py cte 12                      # só consulta
    python tools/homologacao/testar_cte_mdfe.py cte 12 emitir --executar

MDF-e de carga própria (sem CT-e), a partir de uma NF-e AUTORIZADA em homologação:
    python tools/homologacao/testar_cte_mdfe.py nfe 45 gerar-mdfe --executar \\
        --placa ABC1D23 --tara 2000 --condutor "Nome do Condutor" --cpf 00000000000 [--peso 50]
    depois: mdfe <id> emitir --executar  (e encerrar ou cancelar)
"""
import argparse, os, sys

from seed_empresa_teste import chamar, login, PORTA_CADASTRO

PORTA_FISCAL = 8089
JUSTIFICATIVA = 'Cancelamento de teste em ambiente de homologacao'
ACOES = {'cte': ('consultar', 'emitir', 'cancelar'), 'mdfe': ('consultar', 'emitir', 'encerrar', 'cancelar'),
         'nfe': ('consultar', 'gerar-mdfe')}
BASES = {'cte': 'ctes', 'mdfe': 'mdfes', 'nfe': 'notas-fiscais'}


def pedido_carga_propria(args, nota):
    faltam = [n for n in ('placa', 'tara', 'condutor', 'cpf') if getattr(args, n) in (None, '')]
    if faltam:
        raise SystemExit('Informe ' + ', '.join('--' + n for n in faltam))
    if nota.get('situacao') != 'AUTORIZADA':
        raise SystemExit(f"RECUSADO: NF-e está {nota.get('situacao')}; precisa estar AUTORIZADA")
    corpo = {'empresaId': nota['empresaId'], 'nfeIds': [nota['id']], 'veiculoPlaca': args.placa.upper(),
             'veiculoTaraKg': args.tara, 'condutorNome': args.condutor, 'condutorCpf': args.cpf, 'tipoRodado': '05'}
    if args.peso:
        corpo['pesoBrutoKg'] = args.peso
    return corpo


def exigir_homologacao(documento, configuracao):
    for origem, ambiente in (('documento', documento.get('ambiente')),
                             ('configuração fiscal da empresa', configuracao.get('ambienteFiscal'))):
        if ambiente != 'HOMOLOGACAO':
            raise SystemExit(f'RECUSADO: {origem} com ambiente {ambiente!r}; este roteiro só roda em HOMOLOGACAO (tpAmb=2)')


def resumo(doc):
    chave = doc.get('chaveAcesso') or ''
    print(f"situação={doc.get('situacao')} ambiente={doc.get('ambiente')} chave=...{chave[-6:] or '-'} "
          f"mensagem={doc.get('mensagemSefaz') or '-'}")


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    p = argparse.ArgumentParser(description='CT-e/MDF-e em homologação, via API local')
    p.add_argument('tipo', choices=ACOES)
    p.add_argument('id', type=int)
    p.add_argument('acao', nargs='?', default='consultar')
    p.add_argument('--executar', action='store_true')
    p.add_argument('--placa')
    p.add_argument('--tara', type=float, help='tara do veículo em kg')
    p.add_argument('--condutor')
    p.add_argument('--cpf', help='CPF do condutor, só números')
    p.add_argument('--peso', type=float, help='peso bruto em kg, se a NF-e não informar')
    args = p.parse_args()
    if args.acao not in ACOES[args.tipo]:
        p.error(f'ação inválida para {args.tipo}: use {", ".join(ACOES[args.tipo])}')

    env = {k: (os.environ.get(k) or '').strip() for k in ('CACTUS_HML_USUARIO', 'CACTUS_HML_SENHA_ARQUIVO')}
    if not all(env.values()):
        raise SystemExit('Defina CACTUS_HML_USUARIO e CACTUS_HML_SENHA_ARQUIVO (ver seed.env.exemplo).')
    token = login(env)
    base = f'/api/v1/{BASES[args.tipo]}/{args.id}'
    doc = chamar(PORTA_FISCAL, 'GET', base, token=token)
    config = chamar(PORTA_CADASTRO, 'GET', f"/api/v1/empresas/{doc['empresaId']}/configuracao-fiscal", token=token)
    exigir_homologacao(doc, config)
    resumo(doc)
    if args.acao == 'consultar':
        return 0
    if not args.executar:
        print(f'Nada foi enviado. Rode com --executar para {args.acao}.')
        return 0
    if args.acao == 'gerar-mdfe':
        mdfe = chamar(PORTA_FISCAL, 'POST', '/api/v1/mdfes/carga-propria', pedido_carga_propria(args, doc), token)
        resumo(mdfe)
        print(f"MDF-e #{mdfe['id']} gerado em rascunho. Próximo: mdfe {mdfe['id']} emitir --executar")
        return 0
    corpo = {'justificativa': JUSTIFICATIVA} if args.acao == 'cancelar' else None
    resumo(chamar(PORTA_FISCAL, 'POST', f'{base}/{args.acao}', corpo, token))
    return 0


if __name__ == '__main__':
    sys.exit(main())
