"""Usuários da loja (gerente e caixas) com papel por empresa; o PDV os importa como operadores. Senhas aleatórias gravadas só em arquivo local."""
import os, secrets, api
S = os.environ['S']
api.login('e2e.fluxo', open(S + '/e2e.pw').read().strip())
colabs = {c['nome']: c['id'] for c in api.tudo('cad', '/api/v1/colaboradores')}
existentes = {u['login']: u for u in api.tudo('seg', '/api/v1/usuarios')}
linhas = []
for login, nome, colab, papel in [('gerente.marcos', 'Marcos Teixeira (Gerente)', 'Marcos Teixeira Gerente', 2), ('caixa.tatiane', 'Tatiane Freitas (Caixa)', 'Tatiane Freitas Operadora de Caixa', 4),
                                   ('caixa.jonas', 'Jonas Batista (Caixa)', 'Jonas Batista Operador de Caixa', 4)]:
    if login in existentes:
        continue
    senha = secrets.token_urlsafe(12)
    u = api.post('seg', '/api/v1/usuarios', {'login': login, 'senha': senha, 'nome': nome, 'email': f'{login}@cactus-demo.com.br', 'colaboradorId': colabs[colab], 'ativo': True})
    api.post('seg', f'/api/v1/usuarios/{u["id"]}/papeis-empresa', {'papelId': papel, 'empresaId': 1})
    linhas.append(f'{login}={senha}')
open(S + '/usuarios_loja.txt', 'a').write('\n'.join(linhas) + ('\n' if linhas else ''))
print('usuários criados', len(linhas))
