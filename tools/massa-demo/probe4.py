import os, api
api.login('e2e.fluxo', open(os.environ['PW']).read().strip())
print([(x['id'],x['nome'],x.get('vistaPrazo')) for x in api.tudo('vend','/api/v1/condicoes-pagamento')])
print([(x['id'],x['nome']) for x in api.tudo('vend','/api/v1/notas-fiscais-tipos')])
print([(x['id'],x['codigo'],x['descricao'],x['situacao']) for x in api.tudo('cad','/api/v1/formas-pagamento')])
