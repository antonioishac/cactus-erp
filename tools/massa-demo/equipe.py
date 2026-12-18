"""Equipe da loja: cargos, setores, colaboradores, vendedores com comissão e depósito da loja."""
import random

import api
from cadastros import indice
from dados import cpf, nome_pessoa, endereco, telefone

EQUIPE = [  # (nome, cargo, setor, vendedor?)
    ('Marcos Teixeira Gerente', 'Gerente de Loja', 'Administrativo', False),
    ('Patrícia Nunes Compradora', 'Comprador', 'Suprimentos', False),
    ('Renato Cavalcanti Estoquista', 'Estoquista', 'Suprimentos', False),
    ('Aline Barros Vendedora', 'Vendedor', 'Comercial', True),
    ('Rodrigo Pires Vendedor', 'Vendedor', 'Comercial', True),
    ('Camila Duarte Vendedora', 'Vendedor', 'Comercial', True),
    ('Fábio Moura Vendedor', 'Vendedor', 'Comercial', True),
    ('Tatiane Freitas Operadora de Caixa', 'Operador de Caixa', 'Frente de Loja', False),
    ('Jonas Batista Operador de Caixa', 'Operador de Caixa', 'Frente de Loja', False),
    ('Lívia Campos Financeiro', 'Analista Financeiro', 'Administrativo', False),
]


def montar():
    cargos_nomes = sorted({e[1] for e in EQUIPE})
    setores_nomes = sorted({e[2] for e in EQUIPE})
    ex_c = indice('cad', '/api/v1/cargos', 'nome')
    ex_s = indice('cad', '/api/v1/setores', 'nome')
    cargos = {n: (ex_c.get(n) or api.post('cad', '/api/v1/cargos', {'nome': n, 'salario': 2200 + 400 * len(n) % 3000, 'situacao': 'ATIVO'}))['id'] for n in cargos_nomes}
    setores = {n: (ex_s.get(n) or api.post('cad', '/api/v1/setores', {'nome': n, 'situacao': 'ATIVO'}))['id'] for n in setores_nomes}
    colabs = {c['nome']: c for c in api.tudo('cad', '/api/v1/colaboradores')}
    perfis = {p['nome']: p for p in api.tudo('vend', '/api/v1/comissao-perfis')}
    perfil = (perfis.get('Padrão 3%') or api.post('vend', '/api/v1/comissao-perfis', {'codigo': 'P3', 'nome': 'Padrão 3%', 'situacao': 'ATIVO'}))['id']
    vendedores_existentes = {v['colaboradorId']: v for v in api.tudo('vend', '/api/v1/vendedores')}
    resultado = {'colaboradores': {}, 'vendedores': []}
    for i, (nome, cargo, setor, vendedor) in enumerate(EQUIPE):
        r = random.Random(4000 + i)
        c = colabs.get(nome)
        if not c:
            c = api.post('cad', '/api/v1/colaboradores', {
                'nome': nome, 'tipoPessoa': 'FISICA', 'cpf': cpf(r), 'dataNascimento': f'19{r.randint(70, 99)}-0{r.randint(1, 9)}-1{r.randint(0, 9)}',
                'email': f'{nome.split()[0].lower()}{i}@cactus-demo.com.br', 'enderecos': [endereco(r)], 'contatos': [], 'telefones': [telefone(r)],
                'cargoId': cargos[cargo], 'setorId': setores[setor], 'matricula': f'M{1000 + i}', 'dataAdmissao': f'202{r.randint(1, 5)}-0{r.randint(1, 9)}-10',
                'comissaoVista': 3 if vendedor else None, 'comissaoPrazo': 2 if vendedor else None, 'situacao': 'ATIVO'})
        resultado['colaboradores'][nome] = c['id']
        if vendedor:
            v = vendedores_existentes.get(c['id']) or api.post('vend', '/api/v1/vendedores', {
                'colaboradorId': c['id'], 'comissaoPerfilId': perfil, 'comissaoPercentual': 3, 'metaVenda': 25000 + 5000 * i, 'situacao': 'ATIVO'})
            resultado['vendedores'].append(v['id'])
    return resultado
