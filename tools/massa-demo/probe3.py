import os, api
api.login('e2e.fluxo', open(os.environ['PW']).read().strip())
print(api.get('est','/api/v1/depositos',page=0,size=10)['conteudo'])
print([ (c['id'],c['nome']) for c in api.get('cad','/api/v1/colaboradores',page=0,size=20)['conteudo']])
print(api.get('comp','/api/v1/configuracao-compras/empresa/1'))
print(api.get('est','/api/v1/configuracao-estoque/empresa/1'))
