import os, api
api.login('e2e.fluxo', open(os.environ['S'] + '/e2e.pw').read().strip())
print(api.put('cad', '/api/v1/empresas/1/configuracao-operacional', {'permiteMesas': False, 'permiteComandas': False, 'permiteDelivery': True, 'permiteMesaAvulsa': False, 'limiteDescontoItemPercentual': 10, 'limiteDescontoVendaPercentual': 10, 'limiteDescontoVendaValor': 100, 'limiteAcrescimoItemPercentual': 5, 'limiteAcrescimoVendaPercentual': 5, 'permiteDescontoAcimaLimite': False}))
