"""Repõe estoque no depósito da loja e reprocessa os registros do PDV que o ERP recusou por "saldo insuficiente".

O PDV de demonstração vendeu mais do que o ERP tinha naquele depósito (o saldo local do PDV não era o do ERP).
Variáveis: PW (arquivo com a senha), MASSA_USUARIO, DEPOSITO_LOJA (padrão 6), QTD (padrão 150).
"""
import os, api

api.login(os.environ.get('MASSA_USUARIO', 'navegacao.cactus'), open(os.environ['PW']).read().strip())
dep = int(os.environ.get('DEPOSITO_LOJA', '6'))
qtd = int(os.environ.get('QTD', '150'))

erros = api.tudo('sinc', '/api/v1/sync/registros', status='ERRO')
print('registros com erro:', len(erros))

prod = [p for p in api.tudo('cad', '/api/v1/produtos') if str(p.get('codigoInterno', '')).startswith('DEMO-') and p.get('situacao') == 'ATIVO']
ok = falha = 0
for p in prod:
    try:
        api.post('est', '/api/v1/movimentos', {'produtoId': p['id'], 'depositoId': dep, 'tipoMovimento': 'ENTRADA', 'quantidade': qtd,
                                               'custoUnitario': p.get('valorCusto') or 1, 'origemTipo': 'AJUSTE_MANUAL',
                                               'observacao': 'Reposição da loja (demo) para o caixa vender'})
        ok += 1
    except api.Erro as e:
        falha += 1
        if falha <= 3:
            print('entrada falhou:', str(e)[:200])
print('entradas ok/falha:', ok, falha)

re = 0
for r in erros:
    try:
        api.post('sinc', f'/api/v1/sync/registros/{r["id"]}/reprocessar')
        re += 1
    except api.Erro as e:
        print('reprocessar falhou:', str(e)[:160])
        break
print('reprocessados:', re)
