import os, api, json
S = os.environ['S']
api.login('e2e.fluxo', open(S + '/e2e.pw').read().strip())


r = api.post('seg', '/api/v1/sincronizacao/clientes-loja', {'empresaId': 1, 'descricao': 'Loja Demo - PDV e2e'})
open(S + '/loja.env', 'w').write(f"CACTUS_SYNC_CLIENT_ID={r['clientId']}\nCACTUS_SYNC_CLIENT_SECRET={r['clientSecret']}\n")
print('client', r['clientId'])
