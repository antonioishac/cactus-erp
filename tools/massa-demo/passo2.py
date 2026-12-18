import os
import api
import cadastros
import equipe
import suprimentos

api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
eq = equipe.montar()
print('equipe', len(eq['colaboradores']), 'vendedores', len(eq['vendedores']))
deps = suprimentos.depositos()
print('depósitos', {k: v['id'] for k, v in deps.items()})
produtos = [p for p in api.tudo('cad', '/api/v1/produtos') if p['codigoInterno'].startswith('DEMO-')]
fornecedores = [f['id'] for f in api.tudo('cad', '/api/v1/fornecedores') if f['email'] and 'fornecedor' in f['email']]
print('produtos', len(produtos), 'fornecedores', len(fornecedores))
comprador = eq['colaboradores']['Patrícia Nunes Compradora']
print('compras', suprimentos.comprar(produtos, fornecedores, comprador, deps['PRINCIPAL']['id']))
print('estoque', suprimentos.ajustes_e_rastreio(produtos, deps))
