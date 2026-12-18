import os, api
api.login('e2e.fluxo', open(os.environ['PW']).read().strip())
for nome, srv, c in [('clientes','cad','/api/v1/clientes'),('fornecedores','cad','/api/v1/fornecedores'),('colaboradores','cad','/api/v1/colaboradores'),
    ('produtos','cad','/api/v1/produtos'),('marcas','cad','/api/v1/marcas'),('grupos','cad','/api/v1/produto-grupos'),('unidades','cad','/api/v1/produto-unidades'),
    ('empresas','cad','/api/v1/empresas'),('depositos','est','/api/v1/depositos'),('saldos','est','/api/v1/saldos'),('vendas','vend','/api/v1/vendas'),
    ('pedidos','comp','/api/v1/pedidos'),('receber','fin','/api/v1/contas-receber'),('leads','crm','/api/v1/leads'),('os','os','/api/v1/os-aberturas')]:
    try:
        r = api.get(srv, c, page=0, size=1)
        print(nome, r['totalRegistros'] if isinstance(r, dict) else len(r))
    except Exception as e: print(nome, 'ERRO', str(e)[:120])
