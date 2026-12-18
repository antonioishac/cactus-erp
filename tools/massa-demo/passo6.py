import os, api
api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
vendas = [v for v in api.tudo('vend', '/api/v1/vendas') if v['situacao'] == 'CONFIRMADA' and v.get('observacao', '') and 'demo' in v['observacao'].lower()]
ok = 0
for v in vendas[:15]:
    try:
        api.post('fisc', f'/api/v1/notas-fiscais/de-venda/{v["id"]}'); ok += 1
    except api.Erro as e:
        if ok == 0: print('nfe falhou', str(e)[:300])
print('NF-e geradas', ok, 'de', len(vendas))
print('ETL', api.post('bi', '/api/v1/etl/executar', None, dataReferencia=__import__('datetime').date.today().isoformat()) if False else '')
