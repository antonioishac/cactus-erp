import os, api
api.login('e2e.fluxo', open(os.environ['PW']).read().strip())
print([(x['id'],x['codigo'],x['descricao'],x['tipo']) for x in api.tudo('fin','/api/v1/naturezas-financeiras',empresaId=1)])
print([(x['id'],x['descricao'] if 'descricao' in x else x) for x in api.tudo('fin','/api/v1/tipos-documento-financeiro')][:8])
print([(x['id'],x['nome'],x['tipo']) for x in api.tudo('fin','/api/v1/contas-bancarias',empresaId=1)])
r=api.get('fin','/api/v1/contas-receber',page=0,size=3,empresaId=1); print(r['totalRegistros'], r['conteudo'][0])
r=api.get('fin','/api/v1/contas-pagar',page=0,size=3,empresaId=1); print(r['totalRegistros'])
