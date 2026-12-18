"""Replica a configuração tributária do grupo-modelo (já homologado no seed) para os grupos da massa e recalcula a tributação dos produtos."""
import os, api
api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
cfgs = api.tudo('cad', '/api/v1/tributacao/configuracoes')
modelo = [c for c in cfgs if c['grupoTributarioId'] == 1]
print('configs', len(cfgs), 'do grupo modelo', len(modelo))
grupos = {g['nome']: g['id'] for g in api.tudo('cad', '/api/v1/tributacao/grupos-tributarios')}
alvo = [grupos['Mercadoria nacional tributada'], grupos['Mercadoria importada']]
tem = {(c['grupoTributarioId'], c['operacaoFiscalId']) for c in cfgs}
for g in alvo:
    for c in modelo:
        if (g, c['operacaoFiscalId']) in tem:
            continue
        corpo = {k: v for k, v in c.items() if k not in ('id', 'grupoTributarioNome', 'operacaoFiscalNome')}
        corpo['grupoTributarioId'] = g
        try:
            api.post('cad', '/api/v1/tributacao/configuracoes', corpo)
        except api.Erro as e:
            print('config falhou', str(e)[:400]); break
ok = 0
for p in api.tudo('cad', '/api/v1/produtos'):
    if not p['codigoInterno'].startswith('DEMO-'):
        continue
    try:
        api.post('cad', f'/api/v1/produtos/{p["id"]}/recalcular-tributacao-padrao', {'operacaoFiscalId': 1, 'ufDestino': 'SP'}); ok += 1
    except api.Erro as e:
        if ok == 0: print('recalc falhou', str(e)[:300])
print('recalculados', ok)
