import os
import api
import comercial

api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
ctx = comercial.preparar()
print('formas', {k: v['id'] for k, v in ctx['formas'].items()}, 'condições', {k: v['id'] for k, v in ctx['conds'].items()})
produtos = [p for p in api.tudo('cad', '/api/v1/produtos') if p['codigoInterno'].startswith('DEMO-')]
clientes = [c['id'] for c in api.tudo('cad', '/api/v1/clientes') if c['email'] and c['email'].endswith('@demo.br') and c['situacao'] == 'ATIVO']
vendedores = [v['id'] for v in api.tudo('vend', '/api/v1/vendedores') if v['situacao'] == 'ATIVO']
deposito = 1
print('vendas', comercial.vender(ctx, clientes, vendedores, produtos, deposito))
