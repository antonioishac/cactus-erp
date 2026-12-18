import os, api
api.login('e2e.fluxo', open(os.environ['S'] + '/e2e.pw').read().strip())
for f in api.tudo('cad', '/api/v1/formas-pagamento'):
    print(f['id'], f['codigo'], f['descricao'], f.get('codigoPagamentoNfce'))
    if not f.get('codigoPagamentoNfce'):
        corpo = {k: f[k] for k in ('codigo', 'descricao', 'icone', 'tef', 'imprimeVinculado', 'permiteTroco', 'tefTipoGp', 'geraParcelas', 'situacao') if k in f}
        corpo['codigoPagamentoNfce'] = f['codigo'] if f['codigo'] != '05' else '15'
        api.put('cad', f'/api/v1/formas-pagamento/{f["id"]}', corpo); print('  -> corrigido', corpo['codigoPagamentoNfce'])
