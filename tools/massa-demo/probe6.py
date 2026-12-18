import os, api
api.login('e2e.fluxo', open(os.environ['PW']).read().strip())
print([(p['id'],p['nome']) for p in api.tudo('seg','/api/v1/papeis')])
