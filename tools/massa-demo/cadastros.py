"""Massa de cadastro: lookups, NCM, fornecedores, clientes e catálogo de produtos de todas as formas."""
import io
import random

import api
from dados import ean13, cnpj, cpf, nome_pessoa, endereco, telefone, RAZOES, FANTASIAS

R = random.Random(20261218)

# grupo -> subgrupo -> [(nome, marca, unidade, custo, margem %, flags)]
GRUPOS = {
    'Bebidas': {
        'Refrigerantes': [('Refrigerante Cola 2L', 'Cactus Bebidas', 'UN', 5.2, 55, 'atacado'), ('Refrigerante Guaraná 2L', 'Cactus Bebidas', 'UN', 4.9, 55, 'atacado'),
                          ('Refrigerante Laranja 350ml', 'Fresca', 'UN', 2.1, 70, ''), ('Refrigerante Limão 600ml', 'Fresca', 'UN', 3.0, 65, ''),
                          ('Refrigerante Zero 2L', 'Cactus Bebidas', 'UN', 5.4, 55, ''), ('Água Tônica 350ml', 'Fresca', 'UN', 2.6, 70, '')],
        'Águas e Sucos': [('Água Mineral 500ml', 'Serra Clara', 'UN', 0.9, 120, 'atacado'), ('Água Mineral 1,5L', 'Serra Clara', 'UN', 1.7, 100, ''),
                          ('Água com Gás 500ml', 'Serra Clara', 'UN', 1.3, 110, ''), ('Suco de Laranja 1L', 'Pomar Real', 'UN', 4.8, 60, ''),
                          ('Suco de Uva Integral 1L', 'Pomar Real', 'UN', 7.9, 55, ''), ('Néctar de Pêssego 1L', 'Pomar Real', 'UN', 4.2, 60, '')],
        'Cervejas': [('Cerveja Pilsen Lata 350ml', 'Dourada', 'UN', 2.4, 75, 'idade,atacado'), ('Cerveja Pilsen Long Neck 355ml', 'Dourada', 'UN', 3.9, 70, 'idade'),
                     ('Cerveja Pilsen Garrafa 600ml', 'Dourada', 'UN', 5.8, 65, 'idade'), ('Cerveja Artesanal IPA 500ml', 'Cervejaria do Vale', 'UN', 12.5, 60, 'idade'),
                     ('Cerveja Sem Álcool 350ml', 'Dourada', 'UN', 3.1, 70, ''), ('Chopp Barril 30L', 'Dourada', 'UN', 310, 35, 'idade')],
        'Vinhos e Destilados': [('Vinho Tinto Seco 750ml', 'Quinta do Sol', 'UN', 28, 80, 'idade'), ('Vinho Branco Suave 750ml', 'Quinta do Sol', 'UN', 26, 80, 'idade'),
                                ('Cachaça Prata 700ml', 'Alambique Mineiro', 'UN', 18, 90, 'idade'), ('Whisky 12 anos 1L', 'Highland', 'UN', 95, 45, 'idade')],
    },
    'Mercearia': {
        'Grãos e Cereais': [('Arroz Tipo 1 5kg', 'Campo Fértil', 'PCT', 18.5, 30, 'atacado'), ('Feijão Carioca 1kg', 'Campo Fértil', 'PCT', 6.9, 40, 'atacado'),
                            ('Feijão Preto 1kg', 'Campo Fértil', 'PCT', 7.4, 40, ''), ('Lentilha 500g', 'Campo Fértil', 'PCT', 5.2, 50, ''),
                            ('Aveia em Flocos 200g', 'Grão de Ouro', 'PCT', 3.4, 60, ''), ('Milho de Pipoca 500g', 'Campo Fértil', 'PCT', 3.9, 55, '')],
        'Massas e Molhos': [('Macarrão Espaguete 500g', 'Massa Nobre', 'PCT', 3.2, 55, 'atacado'), ('Macarrão Parafuso 500g', 'Massa Nobre', 'PCT', 3.2, 55, ''),
                            ('Molho de Tomate 340g', 'Horta Viva', 'UN', 2.4, 65, 'atacado'), ('Extrato de Tomate 190g', 'Horta Viva', 'UN', 2.9, 60, ''),
                            ('Maionese 500g', 'Horta Viva', 'UN', 5.6, 55, ''), ('Ketchup 380g', 'Horta Viva', 'UN', 4.8, 55, '')],
        'Óleos e Temperos': [('Óleo de Soja 900ml', 'Dourado', 'UN', 6.3, 35, 'atacado'), ('Azeite Extra Virgem 500ml', 'Oliveira Velha', 'UN', 28, 45, ''),
                             ('Sal Refinado 1kg', 'Mar Azul', 'PCT', 1.8, 80, ''), ('Açúcar Refinado 1kg', 'Doce Vida', 'PCT', 3.9, 45, 'atacado'),
                             ('Vinagre de Álcool 750ml', 'Horta Viva', 'UN', 2.1, 70, ''), ('Pimenta do Reino 50g', 'Tempero Bom', 'UN', 4.5, 70, '')],
        'Café e Matinais': [('Café Torrado Moído 500g', 'Grão Nobre', 'PCT', 16.9, 40, 'atacado'), ('Achocolatado em Pó 400g', 'Doce Vida', 'UN', 7.2, 55, ''),
                            ('Biscoito Cream Cracker 400g', 'Crocante', 'PCT', 3.6, 60, ''), ('Biscoito Recheado 130g', 'Crocante', 'UN', 2.2, 75, 'atacado'),
                            ('Geleia de Morango 320g', 'Pomar Real', 'UN', 8.9, 50, ''), ('Leite Condensado 395g', 'Doce Vida', 'UN', 5.9, 40, '')],
    },
    'Padaria e Frios': {
        'Padaria': [('Pão Francês', 'Forno Quente', 'KG', 9.5, 70, 'balanca'), ('Pão de Forma 500g', 'Forno Quente', 'PCT', 5.3, 60, ''),
                    ('Bolo de Cenoura (fatia)', 'Forno Quente', 'UN', 3.2, 100, ''), ('Pão de Queijo Congelado 1kg', 'Forno Quente', 'PCT', 14.9, 55, '')],
        'Frios e Laticínios': [('Queijo Mussarela Fatiado', 'Vale do Leite', 'KG', 32, 40, 'balanca'), ('Presunto Fatiado', 'Vale do Leite', 'KG', 24, 45, 'balanca'),
                               ('Leite Integral 1L', 'Vale do Leite', 'UN', 4.4, 35, 'atacado'), ('Iogurte Natural 170g', 'Vale do Leite', 'UN', 2.1, 70, ''),
                               ('Manteiga 200g', 'Vale do Leite', 'UN', 9.9, 45, ''), ('Requeijão Cremoso 200g', 'Vale do Leite', 'UN', 6.4, 50, '')],
    },
    'Hortifruti': {
        'Frutas': [('Banana Prata', 'Sítio Verde', 'KG', 3.9, 60, 'balanca'), ('Maçã Fuji', 'Sítio Verde', 'KG', 7.5, 55, 'balanca'),
                   ('Laranja Pera', 'Sítio Verde', 'KG', 3.2, 65, 'balanca'), ('Mamão Formosa', 'Sítio Verde', 'KG', 4.8, 60, 'balanca')],
        'Legumes e Verduras': [('Tomate Italiano', 'Sítio Verde', 'KG', 6.2, 55, 'balanca'), ('Batata Inglesa', 'Sítio Verde', 'KG', 4.1, 60, 'balanca'),
                               ('Cebola', 'Sítio Verde', 'KG', 3.8, 60, 'balanca'), ('Alface Crespa (un)', 'Sítio Verde', 'UN', 1.9, 90, '')],
    },
    'Limpeza': {
        'Limpeza da Casa': [('Detergente Líquido 500ml', 'Brilho Lar', 'UN', 1.6, 90, 'atacado'), ('Água Sanitária 2L', 'Brilho Lar', 'UN', 4.2, 70, ''),
                            ('Desinfetante Pinho 1L', 'Brilho Lar', 'UN', 4.9, 70, ''), ('Esponja Multiuso 3un', 'Brilho Lar', 'PCT', 3.1, 80, ''),
                            ('Sabão em Pó 1kg', 'Espuma Viva', 'UN', 9.8, 50, 'atacado'), ('Amaciante 2L', 'Espuma Viva', 'UN', 11.5, 50, '')],
        'Papel e Descartáveis': [('Papel Higiênico 12 rolos', 'Folha Suave', 'PCT', 13.9, 50, 'atacado'), ('Papel Toalha 2 rolos', 'Folha Suave', 'PCT', 5.4, 60, ''),
                                 ('Guardanapo 50un', 'Folha Suave', 'PCT', 2.3, 80, ''), ('Saco de Lixo 50L 10un', 'Brilho Lar', 'PCT', 6.5, 60, '')],
    },
    'Higiene e Beleza': {
        'Higiene Pessoal': [('Sabonete 90g', 'Pele Macia', 'UN', 1.4, 110, 'atacado'), ('Shampoo 350ml', 'Pele Macia', 'UN', 9.5, 70, ''),
                            ('Condicionador 350ml', 'Pele Macia', 'UN', 9.9, 70, ''), ('Creme Dental 90g', 'Sorriso', 'UN', 3.2, 80, 'atacado'),
                            ('Escova Dental', 'Sorriso', 'UN', 4.5, 100, ''), ('Desodorante Aerossol 150ml', 'Pele Macia', 'UN', 10.9, 65, '')],
    },
    'Pet Shop': {
        'Alimentação Pet': [('Ração Cães Adultos 10kg', 'Amigo Fiel', 'PCT', 89, 35, ''), ('Ração Gatos 3kg', 'Amigo Fiel', 'PCT', 42, 40, ''),
                            ('Petisco Dental Cães 200g', 'Amigo Fiel', 'PCT', 14.5, 60, '')],
    },
    'Utilidades': {
        'Casa e Cozinha': [('Pilha AA 4un', 'Energia Já', 'PCT', 9.5, 80, ''), ('Lâmpada LED 9W', 'Energia Já', 'UN', 6.5, 90, ''),
                           ('Isqueiro', 'Fogo Lento', 'UN', 1.8, 120, 'idade'), ('Fósforo 40 palitos', 'Fogo Lento', 'UN', 0.9, 150, '')],
    },
}
UNIDADES = {'UN': ('Unidade', False), 'KG': ('Quilograma', True), 'PCT': ('Pacote', False), 'CX': ('Caixa', False), 'LT': ('Litro', True), 'DZ': ('Dúzia', False)}
NCMS = [('22021000', 'Águas adicionadas de açúcar (refrigerantes)'), ('22030000', 'Cervejas de malte'), ('22042100', 'Vinhos em recipientes até 2 L'),
        ('22089000', 'Aguardentes e bebidas destiladas'), ('10063021', 'Arroz parboilizado'), ('07133319', 'Feijão comum'), ('19021900', 'Massas alimentícias'),
        ('15079011', 'Óleo de soja refinado'), ('17019900', 'Açúcar refinado'), ('09012100', 'Café torrado'), ('19053100', 'Biscoitos doces'),
        ('04011010', 'Leite UHT'), ('04061010', 'Queijo fresco'), ('08039000', 'Bananas'), ('07020000', 'Tomates'),
        ('34022000', 'Preparações tensoativas para limpeza'), ('33061000', 'Dentifrícios'), ('23091000', 'Alimentos para cães e gatos'),
        ('85061000', 'Pilhas'), ('96131000', 'Isqueiros'), ('48181000', 'Papel higiênico'), ('19059090', 'Produtos de padaria')]
NCM_POR_SUBGRUPO = {'Refrigerantes': '22021000', 'Águas e Sucos': '22021000', 'Cervejas': '22030000', 'Vinhos e Destilados': '22042100',
                    'Grãos e Cereais': '10063021', 'Massas e Molhos': '19021900', 'Óleos e Temperos': '15079011', 'Café e Matinais': '09012100',
                    'Padaria': '19059090', 'Frios e Laticínios': '04061010', 'Frutas': '08039000', 'Legumes e Verduras': '07020000',
                    'Limpeza da Casa': '34022000', 'Papel e Descartáveis': '48181000', 'Higiene Pessoal': '33061000',
                    'Alimentação Pet': '23091000', 'Casa e Cozinha': '85061000'}
CORES = [(4, 120, 87), (180, 83, 9), (37, 99, 235), (190, 24, 93), (109, 40, 217), (13, 148, 136), (202, 138, 4)]


def indice(srv, caminho, chave, **p):
    return {x[chave]: x for x in api.tudo(srv, caminho, **p)}


def lookup(caminho, chave, corpo_de, itens):
    existentes = indice('cad', caminho, chave)
    return {n: (existentes.get(n) or api.post('cad', caminho, corpo_de(n)))['id'] for n in itens}


def upload_imagem(texto, cor):
    from PIL import Image, ImageDraw
    im = Image.new('RGB', (320, 320), cor)
    d = ImageDraw.Draw(im)
    d.rectangle([20, 20, 300, 300], outline=(255, 255, 255), width=6)
    d.ellipse([110, 60, 210, 160], fill=(255, 255, 255))
    d.text((40, 220), texto[:28], fill=(255, 255, 255))
    buf = io.BytesIO()
    im.save(buf, 'PNG')
    lim = '----massa' + str(R.randint(1000, 9999))
    cab = f'--{lim}\r\nContent-Disposition: form-data; name="arquivo"; filename="foto.png"\r\nContent-Type: image/png\r\n\r\n'.encode()
    _, r = api.chamar('cad', 'POST', '/api/v1/produtos/imagens/upload', bruto=cab + buf.getvalue() + f'\r\n--{lim}--\r\n'.encode(),
                      cabecalhos={'Content-Type': f'multipart/form-data; boundary={lim}'})
    return r['url']


def pessoas():
    forn = indice('cad', '/api/v1/fornecedores', 'nome')
    ids_f = []
    for i in range(12):
        nome = f'{RAZOES[i % len(RAZOES)]} {FANTASIAS[i % len(FANTASIAS)]} {i + 1} Ltda'
        if nome in forn:
            ids_f.append(forn[nome]['id'])
            continue
        b = {'nome': nome, 'tipoPessoa': 'JURIDICA', 'cnpj': cnpj(R), 'nomeFantasia': nome.split(' Ltda')[0], 'inscricaoEstadual': str(R.randint(100000000, 999999999)),
             'email': f'compras{i + 1}@fornecedor{i + 1}.demo.br', 'enderecos': [endereco(R)],
             'contatos': [{'tipoContato': 'EMAIL', 'valor': f'vendas{i + 1}@fornecedor{i + 1}.demo.br', 'principal': True}], 'telefones': [telefone(R)],
             'fornecedorDesde': f'20{R.randint(15, 25)}-0{R.randint(1, 9)}-1{R.randint(0, 9)}', 'prazoEntregaDias': R.choice([2, 3, 5, 7, 10, 15]),
             'observacao': 'Massa de demonstração', 'situacao': 'ATIVO'}
        ids_f.append(api.post('cad', '/api/v1/fornecedores', b)['id'])
    cli = {c.get('email'): c for c in api.tudo('cad', '/api/v1/clientes')}
    ids_c = []
    for i in range(60):
        pj = i % 5 == 0
        R = random.Random(777 + i)  # por índice: reexecutar não duplica nem desloca os dados
        nome = f'{RAZOES[i % len(RAZOES)]} {FANTASIAS[(i * 3) % len(FANTASIAS)]} {i} ME' if pj else nome_pessoa(R)
        if f'cliente{i}@demo.br' in cli:
            ids_c.append(cli[f'cliente{i}@demo.br']['id'])
            continue
        b = {'nome': nome, 'tipoPessoa': 'JURIDICA' if pj else 'FISICA', 'email': f'cliente{i}@demo.br', 'enderecos': [endereco(R)],
             'contatos': [{'tipoContato': 'EMAIL', 'valor': f'cliente{i}@demo.br', 'principal': True}], 'telefones': [telefone(R)],
             'limiteCredito': R.choice([0, 500, 1000, 2500, 5000]), 'taxaDesconto': R.choice([0, 0, 3, 5]), 'situacao': 'ATIVO' if i % 17 else 'INATIVO'}
        if pj:
            b.update(cnpj=cnpj(R), nomeFantasia=nome, inscricaoEstadual='ISENTO')
        else:
            b.update(cpf=cpf(R), dataNascimento=f'19{R.randint(60, 99)}-0{R.randint(1, 9)}-{R.randint(10, 28)}')
        ids_c.append(api.post('cad', '/api/v1/clientes', b)['id'])
    return ids_f, ids_c


def catalogo():
    unid = lookup('/api/v1/produtos-unidade', 'sigla', lambda s: {'sigla': s, 'descricao': UNIDADES[s][0], 'podeFracionar': UNIDADES[s][1], 'situacao': 'ATIVO'}, UNIDADES)
    marcas_nomes = sorted({p[1] for g in GRUPOS.values() for sg in g.values() for p in sg})
    marcas = lookup('/api/v1/produtos-marca', 'nome', lambda n: {'nome': n, 'situacao': 'ATIVO'}, marcas_nomes)
    grupos = lookup('/api/v1/produtos-grupo', 'nome', lambda n: {'nome': n, 'situacao': 'ATIVO'}, GRUPOS)
    sub_ex = indice('cad', '/api/v1/produtos-subgrupo', 'nome')
    subs = {}
    for g, sgs in GRUPOS.items():
        for sg in sgs:
            subs[sg] = (sub_ex.get(sg) or api.post('cad', '/api/v1/produtos-subgrupo', {'produtoGrupoId': grupos[g], 'nome': sg, 'situacao': 'ATIVO'}))['id']
    tipos = lookup('/api/v1/produtos-tipos', 'descricao', lambda n: {'codigo': n[:2].upper(), 'descricao': n, 'situacao': 'ATIVO'}, ['Normal', 'Balança', 'Kit'])
    ncm_ex = indice('cad', '/api/v1/ncm', 'codigo')
    ncm = {c: (ncm_ex.get(c) or api.post('cad', '/api/v1/ncm', {'codigo': c, 'descricao': d}))['id'] for c, d in NCMS}
    gt_ex = indice('cad', '/api/v1/tributacao/grupos-tributarios', 'nome')
    gt = {n: (gt_ex.get(n) or api.post('cad', '/api/v1/tributacao/grupos-tributarios', {'nome': n, 'origemMercadoria': o, 'situacao': 'ATIVO'}))['id']
          for n, o in [('Revenda sujeita a ICMS-ST', '0'), ('Mercadoria nacional tributada', '0'), ('Mercadoria importada', '1')]}
    existentes = indice('cad', '/api/v1/produtos', 'codigoInterno')
    produtos, seq = [], 0
    for g, sgs in GRUPOS.items():
        for sg, itens in sgs.items():
            for nome, marca, un, custo, margem, flags in itens:
                seq += 1
                cod = f'DEMO-{seq:04d}'
                if cod in existentes:
                    produtos.append(existentes[cod])
                    continue
                venda = round(custo * (1 + margem / 100), 2)
                faixas = []
                if 'atacado' in flags:
                    faixas += [{'quantidadeMinima': 6, 'valorUnitario': round(venda * 0.94, 2), 'rotulo': 'ATACADO 6+', 'situacao': 'ATIVO'},
                               {'quantidadeMinima': 24, 'valorUnitario': round(venda * 0.88, 2), 'rotulo': 'ATACADO 24+', 'situacao': 'ATIVO'}]
                if seq % 11 == 0:
                    faixas.append({'quantidadeMinima': 1, 'valorUnitario': round(venda * 0.85, 2), 'rotulo': 'PROMO SEMANA',
                                   'dataInicio': '2026-12-10', 'dataFim': '2026-12-31', 'situacao': 'ATIVO'})
                imagens = []
                if seq % 3 == 0:
                    imagens.append({'url': upload_imagem(nome, CORES[seq % len(CORES)]), 'principal': True, 'ordem': 0, 'situacao': 'ATIVO'})
                elif seq % 3 == 1:
                    imagens.append({'url': f'https://images.demo.cactusdigital.com.br/produtos/{cod.lower()}.jpg', 'principal': True, 'ordem': 0, 'situacao': 'ATIVO'})
                b = {'produtoUnidadeId': unid[un], 'produtoMarcaId': marcas[marca], 'produtoSubgrupoId': subs[sg],
                     'produtoTipoId': tipos['Balança' if 'balanca' in flags else 'Normal'], 'codigoInterno': cod, 'nome': nome,
                     'descricao': f'{nome} - {marca}', 'descricaoPdv': nome[:30].upper(), 'ncmId': ncm[NCM_POR_SUBGRUPO[sg]],
                     'grupoTributarioId': gt['Revenda sujeita a ICMS-ST' if g == 'Bebidas' else 'Mercadoria nacional tributada'],
                     'tipoItemSped': 'MERCADORIA_PARA_REVENDA', 'exigeVerificacaoIdade': 'idade' in flags,
                     'valorCusto': custo, 'valorCompra': custo, 'valorVenda': venda, 'estoqueMinimo': R.choice([5, 10, 20, 30]),
                     'estoqueMaximo': R.choice([100, 200, 400]), 'situacao': 'ATIVO' if seq % 23 else 'INATIVO',
                     'faixasPreco': faixas, 'imagens': imagens}
                if seq % 9:
                    b['gtin'] = ean13('789' + f'{seq:09d}')
                if 'balanca' in flags:
                    b['codigoBalanca'] = 1000 + seq
                produtos.append(api.post('cad', '/api/v1/produtos', b))
    return produtos


def tabelas_de_preco(produtos):
    existentes = indice('cad', '/api/v1/tabelas-precos', 'nome')
    for nome, delta in [('Atacado', -5), ('Cliente VIP', -8), ('Delivery', 8)]:
        if nome in existentes:
            continue
        itens = [{'produtoId': p['id'], 'percentualAjuste': delta} for p in produtos[:25] if p['situacao'] == 'ATIVO']
        try:
            api.post('cad', '/api/v1/tabelas-precos', {'nome': nome, 'descricao': f'Tabela {nome} (demo)', 'tipoAjuste': 'PERCENTUAL_SOBRE_VENDA', 'situacao': 'ATIVO', 'produtos': itens})
        except api.Erro as e:
            print('tabela', nome, 'falhou:', str(e)[:300])
