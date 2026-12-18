import os, api
api.login('e2e.fluxo', open(os.environ['PW']).read().strip())
for c in ['/api/v1/produtos-grupo','/api/v1/produtos-subgrupo','/api/v1/produtos-tipos','/api/v1/produtos-unidade','/api/v1/produtos-marca','/api/v1/tributacao/grupos-tributarios','/api/v1/tributacao/operacoes-fiscais']:
    r = api.get('cad', c, page=0, size=50); l = r['conteudo']
    print(c, r['totalRegistros'], [(x['id'], x.get('nome') or x.get('descricao') or x.get('sigla')) for x in l][:12])
r = api.get('cad','/api/v1/ncm', page=0, size=5); print('ncm', r['totalRegistros'], r['conteudo'][:2])
r = api.get('cad','/api/v1/cest', page=0, size=3); print('cest', r['totalRegistros'])
print(api.get('cad','/api/v1/empresas',page=0,size=10)['conteudo'][0].keys())
