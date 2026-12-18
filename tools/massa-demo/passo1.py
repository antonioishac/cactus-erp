import os
import api
import cadastros

api.login(os.environ.get('MASSA_USUARIO', 'e2e.fluxo'), open(os.environ['PW']).read().strip())
f, c = cadastros.pessoas()
print('fornecedores', len(f), 'clientes', len(c))
produtos = cadastros.catalogo()
print('produtos', len(produtos))
cadastros.tabelas_de_preco(produtos)
