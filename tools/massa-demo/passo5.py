import os
import api
import relacionamento

api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
produtos = [p for p in api.tudo('cad', '/api/v1/produtos') if p['codigoInterno'].startswith('DEMO-')]
clientes = [c['id'] for c in api.tudo('cad', '/api/v1/clientes') if c['email'] and c['email'].endswith('@demo.br') and c['situacao'] == 'ATIVO']
vendedores = [v['id'] for v in api.tudo('vend', '/api/v1/vendedores') if v['situacao'] == 'ATIVO']
colab = next(c['id'] for c in api.tudo('cad', '/api/v1/colaboradores') if 'Estoquista' in c['nome'])
try:
    print('crm', relacionamento.crm(clientes, vendedores))
except api.Erro as e:
    print('crm falhou', str(e)[:500])
