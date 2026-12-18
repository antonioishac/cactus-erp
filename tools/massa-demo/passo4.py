import os
import api
import financeiro

api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
fornecedores = [f['id'] for f in api.tudo('cad', '/api/v1/fornecedores') if f['email'] and 'fornecedor' in f['email']]
nat = financeiro.naturezas()
print('despesas fixas criadas', financeiro.despesas_fixas(nat, fornecedores))
try:
    print('tesouraria', financeiro.tesouraria(banco=1, caixa=2))
except api.Erro as e:
    print('tesouraria falhou', str(e)[:300])
print('baixas receber', financeiro.baixar('receber', conta_bancaria=2, fracao_pagas=0.6))
print('baixas pagar', financeiro.baixar('pagar', conta_bancaria=1, fracao_pagas=0.65))
