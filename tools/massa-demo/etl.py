import os, api, datetime
api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
for d in range(0, 1):
    dia = (datetime.date.today() - datetime.timedelta(days=d)).isoformat()
    try:
        api.post('bi', '/api/v1/etl/executar', {'dataReferencia': dia}); print('etl', dia, 'ok')
    except api.Erro as e: print('etl falhou', str(e)[:300])
