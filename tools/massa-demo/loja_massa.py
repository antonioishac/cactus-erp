"""Massa de demonstração da LOJA VIRTUAL (idempotente — pode rodar várias vezes sem duplicar).

Uso (a partir de tools/massa-demo):
    set CACTUS_DEMO_USER=<usuario admin>  e  CACTUS_DEMO_PW_FILE=<arquivo com a senha>   (nunca no código/git)
    python loja_massa.py [etapas...]       etapas: lojas catalogo pedidos avaliacoes validar   (sem argumento = todas)

As IMAGENS são ILUSTRAÇÕES PRÓPRIAS de demonstração (loja_img.py), a substituir por fotos reais do lojista.
Avaliações/clientes de demonstração entram direto no MySQL local (a API só permite avaliar com pedido entregue de cada comprador).
"""
import io, os, subprocess, sys, uuid, random, hashlib, json
from concurrent.futures import ProcessPoolExecutor

import api
import loja_catalogo as C
import loja_img as I

CACHE = os.environ.get('CACTUS_DEMO_CACHE') or os.path.join(os.path.dirname(os.path.abspath(__file__)), 'data', 'img_cache')
USUARIO = os.environ.get('CACTUS_DEMO_USER', 'navegacao.cactus')
SENHA_ARQ = os.environ.get('CACTUS_DEMO_PW_FILE')


def _retry(fn):
    import time, socket
    def w(*a, **k):
        for t in range(6):
            try:
                return fn(*a, **k)
            except (TimeoutError, socket.timeout, ConnectionError, OSError) as e:
                if isinstance(e, api.Erro):
                    raise
                time.sleep(5 * (t + 1))
        return fn(*a, **k)
    return w


api.chamar = _retry(api.chamar)


def entrar():
    senha = open(SENHA_ARQ).read().strip() if SENHA_ARQ else os.environ['CACTUS_DEMO_PW']
    api.login(USUARIO, senha)


def multipart(campo, nome, tipo, dados):
    b = uuid.uuid4().hex
    corpo = (f'--{b}\r\nContent-Disposition: form-data; name="{campo}"; filename="{nome}"\r\nContent-Type: {tipo}\r\n\r\n').encode() + dados + f'\r\n--{b}--\r\n'.encode()
    return corpo, {'Content-Type': f'multipart/form-data; boundary={b}'}


def enviar(metodo, caminho, nome, tipo, dados):
    corpo, cab = multipart('arquivo', nome, tipo, dados)
    return api.chamar('loja', metodo, caminho, bruto=corpo, cabecalhos=cab)[1]


def sql(texto, lote=True):
    """Executa SQL no MySQL do container local (senha vem do ambiente do container, nunca impressa)."""
    r = subprocess.run(['docker', 'exec', '-i', 'cactus-mysql', 'sh', '-c',
                        'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" --default-character-set=utf8mb4 -N -B cactus_loja'],
                       input=texto.encode('utf-8'), capture_output=True)
    if r.returncode != 0:
        raise RuntimeError(r.stderr.decode('utf-8', 'replace')[-600:])
    return r.stdout.decode('utf-8', 'replace')


def q(v):
    return "'" + str(v).replace('\\', '\\\\').replace("'", "''") + "'"


# ------------------------------------------------------------------ lojas, categorias, atributos
def garantir_loja(sub, nome, cor, frete_gratis, razao, email, tel, plano='PREMIUM'):
    for l in api.tudo('loja', '/api/v1/lojas'):
        if l['subdominio'] == sub:
            corpo = dict(nome=l['nome'], razaoSocial=l['razaoSocial'] or razao, cnpj=l['cnpj'], empresaId=l['empresaId'], subdominio=sub,
                         emailContato=l['emailContato'] or email, telefone=l['telefone'] or tel, planoAssinatura=l['planoAssinatura'],
                         freteGratisAcima=frete_gratis, corPrimaria=cor)
            return api.put('loja', f"/api/v1/lojas/{l['id']}", corpo)
    return api.post('loja', '/api/v1/lojas', dict(nome=nome, razaoSocial=razao, subdominio=sub, emailContato=email, telefone=tel,
                                                 planoAssinatura=plano, freteGratisAcima=frete_gratis, corPrimaria=cor))


def garantir_categoria(loja_id, nome, pai=None, ordem=0, cache={}):
    if loja_id not in cache:
        cache[loja_id] = {(c['nome'], c.get('categoriaPaiId')): c for c in api.tudo('loja', '/api/v1/categorias-loja', lojaId=loja_id)}
    chave = (nome, pai)
    if chave not in cache[loja_id]:
        cache[loja_id][chave] = api.post('loja', '/api/v1/categorias-loja', dict(lojaId=loja_id, categoriaPaiId=pai, nome=nome, ordem=ordem))
    return cache[loja_id][chave]['id']


def garantir_atributos(cat_id, definicao):
    """definicao: nome -> [opções]. Devolve nome -> (id, {valor: id})."""
    existentes = {a['nome']: a for a in api.tudo('loja', '/api/v1/atributos-categoria', categoriaLojaId=cat_id)}
    saida = {}
    for ordem, (nome, opcoes) in enumerate(definicao.items()):
        a = existentes.get(nome)
        if not a:
            a = api.post('loja', '/api/v1/atributos-categoria', dict(categoriaLojaId=cat_id, nome=nome, tipo='LISTA', obrigatorio=True,
                                                                     geraVariacao=True, ordem=ordem,
                                                                     opcoes=[dict(valor=v, ordem=i) for i, v in enumerate(opcoes)]))
        else:
            tem = {o['valor'] for o in a.get('opcoes', [])}
            for i, v in enumerate(opcoes):
                if v not in tem:
                    api.post('loja', f"/api/v1/atributos-categoria/{a['id']}/opcoes", dict(valor=v, ordem=i))
        saida[nome] = a['id']
    return saida


def etapa_lojas():
    L = {}
    L['tech'] = garantir_loja('cactus-tech', 'Cactus Tech', '#0d9488', 299, 'Cactus Tech Comércio de Eletrônicos Ltda', 'contato@cactustech.demo', '11987654321')
    L['boutique'] = garantir_loja('boutique-maria', 'Boutique Maria', '#9f1239', 399, 'Boutique Maria Moda Feminina Ltda', 'contato@boutiquemaria.demo', '11976543210', 'BASICO')
    L['merc'] = garantir_loja('mercadinho-cactus', 'Mercadinho Cactus', '#16a34a', 149, 'Mercadinho Cactus Alimentos Ltda', 'contato@mercadinhocactus.demo', '11965432109')
    for k, cor, txt, suf in (('tech', '#0d9488', 'cactus tech', 'eletrônicos & gamer'), ('boutique', '#9f1239', 'boutique maria', 'moda feminina'),
                             ('merc', '#16a34a', 'mercadinho cactus', 'do dia a dia')):
        enviar('PUT', f"/api/v1/lojas/{L[k]['id']}/logo", 'logo.png', 'image/png', I.logo(txt, cor, suf))
    print('lojas', {k: v['id'] for k, v in L.items()})
    return {k: v['id'] for k, v in L.items()}


# ------------------------------------------------------------------ produtos
def preco_promo(p):
    return round(p * 0.85) - 0.1 if p >= 20 else round(p * 0.85, 1)


def gtin(contador):
    return C.ean13(789990000000 + contador)


def estoque(r, esgotado):
    if esgotado:
        return 0
    x = r.random()
    return 0 if x < .07 else r.randint(1, 5) if x < .2 else r.randint(6, 60)


def img_cache(chave, tipo, cor, visao, extra, nome):
    caminho = os.path.join(CACHE, chave + '.jpg')
    if not os.path.exists(caminho):
        os.makedirs(CACHE, exist_ok=True)
        with open(caminho, 'wb') as f:
            f.write(I.renderizar(tipo, cor, visao, extra, nome))
    return caminho


def _tarefa(args):
    return img_cache(*args)


def planejar_imagens(chave_base, tipo, cores, extra, nome, n, caps=None):
    """Lista de tarefas de imagem (n vistas; cores alternam entre as variantes)."""
    visoes = [0, 1, 3, 2, 4, 5][:n]
    out = []
    for i, v in enumerate(visoes):
        cor = (cores or ['Grafite'])[i % len(cores or ['x'])] if cores else 'Grafite'
        ex = dict(extra)
        if caps:
            ex['capacidade'] = caps[i % len(caps)].replace(' ', '')
        out.append((f'{chave_base}_{i}', tipo, cor, v, ex, nome))
    return out


def montar_descricao(cat, nome, marca, idx, extra_txt=''):
    pool = C.POOL[cat]
    r = random.Random(idx)
    pts = r.sample(pool, 4)
    txt = (f'{C.INTRO[cat]} O {nome} é da linha {marca}, pensada para entregar desempenho de verdade com preço justo.\n\n'
           'Destaques:\n' + '\n'.join('• ' + p for p in pts) +
           '\n\nNa caixa: produto, manual em português e termo de garantia.\nGarantia de 12 meses direto com a loja. Nota fiscal em todas as compras.')
    return txt[:1990]


def produtos_existentes(loja_id):
    return {p['nome']: p for p in api.tudo('loja', '/api/v1/produtos-loja', lojaId=loja_id)}


def subir_imagens(produto_id, caminhos, minimo=3):
    ja = api.get('loja', f'/api/v1/produtos-loja/{produto_id}/imagens')
    if len(ja) >= minimo:
        return 0
    for c in caminhos[len(ja):]:
        with open(c, 'rb') as f:
            enviar('POST', f'/api/v1/produtos-loja/{produto_id}/imagens', os.path.basename(c), 'image/jpeg', f.read())
    return len(caminhos) - len(ja)


def etapa_catalogo(ids):
    entrar() if False else None
    tarefas = []
    # ---- planejamento das imagens (gera em paralelo)
    plano_tech = []
    for idx, p in enumerate(C.T):
        n = 3 + (idx % 4)
        caps = [v for v, _ in p['dim2']] if p['cat'] == 'SSD' else None
        tarefas_p = planejar_imagens(f'tech{idx:03d}', p['tipo'], p['cores'], p['extra'], p['nome'], n, caps)
        plano_tech.append(tarefas_p)
        tarefas += tarefas_p
    plano_m = []
    for idx, p in enumerate(C.M):
        n = 3 + (idx % 3)
        t_ = planejar_imagens(f'moda{idx:03d}', p['tipo'], p['cores'], p['extra'], p['nome'], n)
        plano_m.append(t_)
        tarefas += t_
    plano_f = []
    for idx, p in enumerate(C.F):
        t_ = planejar_imagens(f'merc{idx:03d}', p['tipo'], [p['cor']], dict(p_ := {'rotulo': p['rotulo'], 'accent': (22, 163, 74)}), p['nome'], 3)
        plano_f.append(t_)
        tarefas += t_
    falta = [t for t in tarefas if not os.path.exists(os.path.join(CACHE, t[0] + '.jpg'))]
    print(f'imagens: {len(tarefas)} planejadas, {len(falta)} a gerar')
    if falta:
        with ProcessPoolExecutor(max_workers=max(2, (os.cpu_count() or 4) - 1)) as ex:
            list(ex.map(_tarefa, falta, chunksize=4))
    caminho = lambda t_: os.path.join(CACHE, t_[0] + '.jpg')

    # ---- TECH
    loja = ids['tech']
    cats = {}
    for pos, (pai, filhos) in enumerate(C.TECH_ARVORE):
        pid = garantir_categoria(loja, pai, None, pos)
        cats[pai] = pid
        for j, filho in enumerate(filhos):
            cats[filho] = garantir_categoria(loja, filho, pid, j)
    atribs = {c: garantir_atributos(cats[c], d) for c, d in C.TECH_ATRIBUTOS.items()}
    ex = produtos_existentes(loja)
    novos = variantes_novas = imgs = 0
    gt = 0
    for idx, p in enumerate(C.T):
        r = random.Random(1000 + idx)
        a = atribs[p['cat']]
        chaves = list(C.TECH_ATRIBUTOS[p['cat']].keys())
        cor_attr = 'Cor' if 'Cor' in chaves else None
        outros = [k for k in chaves if k != 'Cor']
        dim2_attr = outros[0]
        fixo = outros[1] if len(outros) > 1 else None
        prod = ex.get(p['nome'])
        if not prod:
            prod = api.post('loja', '/api/v1/produtos-loja', dict(lojaId=loja, categoriaLojaId=cats[p['cat']], nome=p['nome'],
                                                                 descricao=montar_descricao(p['cat'], p['nome'], p['marca'], idx), marca=p['marca']))
            novos += 1
        skus = {v['sku'] for v in prod.get('variantes', [])}
        promo = p.get('promo') or idx % 7 == 3
        combos = [(c_, d_) for c_ in (p['cores'] or [None]) for d_ in p['dim2']][:4]
        for k, (cor_v, (d2, delta)) in enumerate(combos):
            sku = f'CT{idx + 1:03d}-' + (''.join(ch for ch in (cor_v or 'U').upper() if ch.isalpha())[:3]) + f'-{k + 1}'
            gt += 1
            if sku in skus:
                continue
            preco = round(p['preco'] + delta, 1) - 0.1 if round(p['preco'] + delta, 1) == int(p['preco'] + delta) else round(p['preco'] + delta, 2)
            preco = max(preco, 9.9)
            vals = []
            if cor_attr and cor_v:
                vals.append(dict(atributoCategoriaId=a['Cor'], valor=cor_v))
            vals.append(dict(atributoCategoriaId=a[dim2_attr], valor=d2))
            if fixo:
                taxa = '165 Hz' if '165' in p['nome'] else '144 Hz' if '144' in p['nome'] or 'Ultrawide' in p['nome'] else '75 Hz'
                vals.append(dict(atributoCategoriaId=a[fixo], valor=taxa))
            esg = p.get('esgotado') or (k == 1 and idx % 5 == 0)
            api.post('loja', f"/api/v1/produtos-loja/{prod['id']}/variantes", dict(
                sku=sku, gtin=C.ean13(789990000000 + idx * 10 + k), precoVenda=preco,
                precoPromocional=preco_promo(preco) if promo and not p.get('esgotado') else None,
                estoqueQuantidade=estoque(r, esg), pesoKg=round(r.uniform(.05, 1.8), 3) if p['cat'] != 'Monitores' else round(r.uniform(3.5, 8), 2),
                ncm=C.NCM[p['cat']], csosn='102', valoresAtributos=vals))
            variantes_novas += 1
        imgs += subir_imagens(prod['id'], [caminho(t_) for t_ in plano_tech[idx]])
    print(f'tech: {novos} produtos novos, {variantes_novas} variantes novas, {imgs} imagens enviadas')

    # ---- BOUTIQUE
    loja = ids['boutique']
    cats_m = {c: garantir_categoria(loja, c, None, i) for i, c in enumerate(C.MODA_CATS)}
    atr_m = {}
    for c in C.MODA_CATS:
        cores = sorted({cor for p in C.M if p['cat'] == c for cor in p['cores']})
        tams = []
        for p in C.M:
            if p['cat'] == c:
                for tm in p['tamanhos']:
                    if tm not in tams:
                        tams.append(tm)
        ordem = {'P': 0, 'M': 1, 'G': 2, 'GG': 3}
        tams.sort(key=lambda x: (ordem.get(x, 9), x))
        atr_m[c] = garantir_atributos(cats_m[c], {'Tamanho': tams, 'Cor': cores})
    ex = produtos_existentes(loja)
    novos = variantes_novas = imgs = 0
    for idx, p in enumerate(C.M):
        r = random.Random(2000 + idx)
        a = atr_m[p['cat']]
        prod = ex.get(p['nome'])
        if not prod:
            desc = (p['desc'] + '\n\nComposição e cuidados: lavar à mão ou na máquina em ciclo delicado, não usar alvejante, passar em temperatura média.\n'
                    'Tabela de medidas disponível no atendimento. Trocas em até 30 dias.')
            prod = api.post('loja', '/api/v1/produtos-loja', dict(lojaId=loja, categoriaLojaId=cats_m[p['cat']], nome=p['nome'], descricao=desc, marca='Boutique Maria'))
            novos += 1
        skus = {v['sku'] for v in prod.get('variantes', [])}
        tams = p['tamanhos']
        usar_t = tams[1:3] if len(tams) > 3 else tams[:2]
        if p['cat'] in ('Bolsas',):
            usar_t = tams[:1]
        combos = [(c_, t_) for c_ in p['cores'][:2] for t_ in usar_t][:4]
        promo = p['promo']
        for k, (cor_v, tam) in enumerate(combos):
            sku = f'BM{idx + 1:03d}-{"".join(ch for ch in cor_v.upper() if ch.isalpha())[:3]}-{tam}'
            if sku in skus:
                continue
            api.post('loja', f"/api/v1/produtos-loja/{prod['id']}/variantes", dict(
                sku=sku, gtin=C.ean13(789991000000 + idx * 10 + k), precoVenda=p['preco'],
                precoPromocional=preco_promo(p['preco']) if promo and not p['esgotado'] else None,
                estoqueQuantidade=estoque(r, p['esgotado']), pesoKg=round(r.uniform(.2, 1.0), 2), ncm='61044200', csosn='102',
                valoresAtributos=[dict(atributoCategoriaId=a['Tamanho'], valor=tam), dict(atributoCategoriaId=a['Cor'], valor=cor_v)]))
            variantes_novas += 1
        imgs += subir_imagens(prod['id'], [caminho(t_) for t_ in plano_m[idx]])
    print(f'boutique: {novos} produtos novos, {variantes_novas} variantes novas, {imgs} imagens')

    # ---- MERCADINHO
    loja = ids['merc']
    cats_f = {c: garantir_categoria(loja, c, None, i) for i, c in enumerate(C.MERC_CATS)}
    atr_f = {c: garantir_atributos(cats_f[c], C.MERC_ATRIBUTOS[c]) for c in C.MERC_CATS}
    ex = produtos_existentes(loja)
    novos = variantes_novas = imgs = 0
    for idx, p in enumerate(C.F):
        r = random.Random(3000 + idx)
        prod = ex.get(p['nome'])
        if not prod:
            prod = api.post('loja', '/api/v1/produtos-loja', dict(
                lojaId=loja, categoriaLojaId=cats_f[p['cat']], nome=p['nome'], marca=p['marca'],
                descricao=f"{p['nome']} da marca {p['marca']}. Produto selecionado, com validade longa e armazenamento em local seco e arejado.\n"
                          'Imagem ilustrativa de demonstração (não é foto real do produto).'))
            novos += 1
        skus = {v['sku'] for v in prod.get('variantes', [])}
        for k, (emb, delta) in enumerate(p['embs']):
            sku = f'MC{idx + 1:03d}-{k + 1}'
            if sku in skus:
                continue
            preco = round(p['preco'] + delta, 2)
            api.post('loja', f"/api/v1/produtos-loja/{prod['id']}/variantes", dict(
                sku=sku, gtin=C.ean13(789992000000 + idx * 10 + k), precoVenda=preco,
                precoPromocional=round(preco * .88, 2) if p['promo'] else None, estoqueQuantidade=estoque(r, False) + 20,
                pesoKg=1.0, ncm='19059090', csosn='102',
                valoresAtributos=[dict(atributoCategoriaId=atr_f[p['cat']]['Embalagem'], valor=emb)]))
            variantes_novas += 1
        imgs += subir_imagens(prod['id'], [caminho(t_) for t_ in plano_f[idx]])
    print(f'mercadinho: {novos} produtos novos, {variantes_novas} variantes novas, {imgs} imagens')


# ------------------------------------------------------------------ cupons
def etapa_cupons(ids):
    import datetime as dt
    hoje = dt.date.today()
    defs = {
        'tech': [('BEMVINDO10', 'PERCENTUAL', 10, 100, hoje + dt.timedelta(days=180), None, False),
                 ('GAMER50', 'VALOR_FIXO', 50, 400, hoje + dt.timedelta(days=90), 200, False),
                 ('FRETEGRATIS', 'VALOR_FIXO', 25, 150, hoje + dt.timedelta(days=60), None, False),
                 ('BLACK2025', 'PERCENTUAL', 25, 200, hoje - dt.timedelta(days=21), None, False),
                 ('ULTIMAS5', 'PERCENTUAL', 15, None, hoje + dt.timedelta(days=30), 5, False),
                 ('SSD15', 'PERCENTUAL', 15, None, hoje + dt.timedelta(days=45), None, True)],
        'boutique': [('MARIA10', 'PERCENTUAL', 10, 150, hoje + dt.timedelta(days=120), None, False),
                     ('VERAO30', 'VALOR_FIXO', 30, 250, hoje + dt.timedelta(days=60), 100, False),
                     ('LIQUIDA25', 'PERCENTUAL', 25, 300, hoje - dt.timedelta(days=10), None, False)],
        'merc': [('PRIMEIRA', 'PERCENTUAL', 8, 60, hoje + dt.timedelta(days=90), None, False),
                 ('FEIRA5', 'VALOR_FIXO', 5, 50, hoje + dt.timedelta(days=30), 50, False)],
    }
    for k, lista in defs.items():
        existentes = {c['codigo'] for c in api.tudo('loja', '/api/v1/cupons', lojaId=ids[k])}
        for cod, tipo, valor, minimo, ate, usos, auto in lista:
            if cod in existentes:
                continue
            cat = None
            if cod == 'SSD15':
                cat = next(c['id'] for c in api.tudo('loja', '/api/v1/categorias-loja', lojaId=ids[k]) if c['nome'] == 'SSD')
            api.post('loja', '/api/v1/cupons', dict(lojaId=ids[k], codigo=cod, tipo=tipo, valor=valor, valorMinimo=minimo, validoAte=ate.isoformat(),
                                                    usosMaximos=usos, automatico=auto, categoriaLojaId=cat))
    # ULTIMAS5 esgotado: todos os usos já realizados
    sql("UPDATE cupom_loja SET usos_realizados = usos_maximos WHERE codigo = 'ULTIMAS5' AND usos_maximos IS NOT NULL;")
    print('cupons ok')


# ------------------------------------------------------------------ pedidos
NOMES = ['Ana Souza', 'Bruno Lima', 'Carla Mendes', 'Diego Ferreira', 'Elisa Rocha', 'Fábio Alves', 'Gabriela Costa', 'Henrique Dias', 'Isabela Martins',
         'João Pereira', 'Karina Ribeiro', 'Lucas Barbosa', 'Marina Cardoso', 'Nicolas Araújo', 'Olívia Nunes', 'Paulo Teixeira', 'Rafaela Gomes',
         'Samuel Moreira', 'Tatiane Freitas', 'Vinícius Campos', 'Yasmin Correia', 'Caio Monteiro', 'Débora Pinto', 'Eduardo Lopes', 'Fernanda Melo']
CIDADES = [('São Paulo', 'SP', '01310100', 'Avenida Paulista', 'Bela Vista'), ('Rio de Janeiro', 'RJ', '22041001', 'Rua Barata Ribeiro', 'Copacabana'),
           ('Belo Horizonte', 'MG', '30130010', 'Avenida Afonso Pena', 'Centro'), ('Curitiba', 'PR', '80010000', 'Rua XV de Novembro', 'Centro'),
           ('Porto Alegre', 'RS', '90010000', 'Rua dos Andradas', 'Centro Histórico'), ('Salvador', 'BA', '40020000', 'Avenida Sete de Setembro', 'Barra')]


def cpf_valido(base9):
    d = [int(x) for x in str(base9).zfill(9)]
    for n in (9, 10):
        s = sum(v * (n + 1 - i) for i, v in enumerate(d))
        d.append((s * 10 % 11) % 10)
    return ''.join(map(str, d))


def etapa_pedidos(ids):
    # um conjunto de estados por loja
    roteiro = {'tech': ['AGUARDANDO'] * 7 + ['PAGO'] * 8 + ['SEPARACAO'] * 5 + ['ENVIADO'] * 8 + ['ENTREGUE'] * 18 + ['CANCELADO'] * 5,
               'boutique': ['AGUARDANDO'] * 3 + ['PAGO'] * 4 + ['ENVIADO'] * 4 + ['ENTREGUE'] * 9 + ['CANCELADO'] * 2,
               'merc': ['AGUARDANDO'] * 2 + ['PAGO'] * 3 + ['ENTREGUE'] * 6 + ['CANCELADO'] * 1}
    for chave, estados in roteiro.items():
        loja = ids[chave]
        ja = [p for p in api.tudo('loja', '/api/v1/pedidos', lojaId=loja) if (p.get('clienteEmail') or '').endswith('@demo.cactus')]
        if len(ja) >= len(estados):
            print(f'pedidos {chave}: já existem {len(ja)}')
            continue
        r = random.Random(hash(chave) % 1000 + 7 if False else {'tech': 11, 'boutique': 12, 'merc': 13}[chave])
        produtos = [p for p in api.tudo('loja', '/api/v1/produtos-loja', lojaId=loja)]
        variantes = [v for p in produtos for v in p['variantes'] if (v.get('estoqueDisponivel') or 0) > 6]
        criados = 0
        for i in range(len(ja), len(estados)):
            est = estados[i]
            nome = NOMES[(i * 7 + len(chave)) % len(NOMES)]
            email = f"{nome.lower().replace(' ', '.').replace('í','i').replace('é','e').replace('ã','a').replace('á','a').replace('ú','u').replace('ç','c').replace('ô','o').replace('ê','e')}.{chave}{i}@demo.cactus"
            cid, uf, cep, rua, bairro = CIDADES[i % len(CIDADES)]
            try:
                cart = api.post('loja', '/api/v1/carrinhos', dict(lojaId=loja))
                token = cart['token']
                for v in r.sample(variantes, r.randint(1, 3)):
                    api.post('loja', f'/api/v1/carrinhos/{token}/itens', dict(varianteProdutoLojaId=v['id'], quantidade=r.choice([1, 1, 1, 2])))
                api.put('loja', f'/api/v1/carrinhos/{token}/contato', dict(email=email))
                try:
                    opcoes = api.get('loja', f'/api/v1/carrinhos/{token}/frete', cep=cep)
                except api.Erro:
                    opcoes = []
                servico = None
                for o in opcoes:
                    servico = o.get('servico') or o.get('codigo') or o.get('nome')
                    break
                corpo = dict(nome=nome, email=email, telefone='119' + str(80000000 + i * 1137), cpf=cpf_valido(123456000 + i * 37),
                             logradouroEntrega=rua, numeroEntrega=str(100 + i * 13), bairroEntrega=bairro, cepEntrega=cep, municipioEntrega=cid, ufEntrega=uf,
                             formaPagamento=r.choice(['PIX', 'PIX', 'CARTAO_CREDITO', 'BOLETO']), servicoFrete=servico or 'RETIRADA_NA_LOJA')
                ped = api.post('loja', f'/api/v1/carrinhos/{token}/finalizar-compra', corpo)
                pid = ped['id'] if 'id' in ped else ped['pedido']['id']
                if est != 'AGUARDANDO':
                    if est == 'CANCELADO':
                        api.post('loja', f'/api/v1/pedidos/{pid}/cancelar', dict(motivo='Cliente desistiu da compra'))
                    else:
                        api.post('loja', f'/api/v1/pedidos/{pid}/confirmar-pagamento', {})
                        if est in ('SEPARACAO', 'ENVIADO', 'ENTREGUE'):
                            api.post('loja', f'/api/v1/pedidos/{pid}/marcar-em-separacao', {})
                        if est in ('ENVIADO', 'ENTREGUE'):
                            api.post('loja', f'/api/v1/pedidos/{pid}/marcar-enviado', dict(transportadora=r.choice(['Correios', 'Jadlog', 'Loggi']), codigoRastreio=f'BR{r.randint(10**8, 10**9)}CT'))
                        if est == 'ENTREGUE':
                            api.post('loja', f'/api/v1/pedidos/{pid}/marcar-entregue', {})
                criados += 1
            except api.Erro as e:
                print('  pedido falhou:', str(e)[:200])
        print(f'pedidos {chave}: {criados} criados')
    # datas espalhadas nos últimos 75 dias (relatórios por período)
    sql("""UPDATE pedido p JOIN cliente_loja c ON c.id = p.cliente_loja_id
           SET p.data_criacao = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL (p.id * 37 % 75) DAY),
               p.data_atualizacao = DATE_SUB(UTC_TIMESTAMP(6), INTERVAL (p.id * 37 % 75) DAY),
               p.data_pagamento = IF(p.data_pagamento IS NULL, NULL, DATE_SUB(UTC_TIMESTAMP(6), INTERVAL (p.id * 37 % 75) DAY))
           WHERE c.email LIKE '%@demo.cactus' AND p.situacao NOT IN ('AGUARDANDO_PAGAMENTO');""")


# ------------------------------------------------------------------ avaliações
BASE = {5: ['Produto excelente, superou minhas expectativas!', 'Chegou antes do prazo e muito bem embalado. Recomendo.', 'Qualidade ótima, vale cada centavo.',
            'Perfeito, exatamente como descrito. Compraria de novo.', 'Muito bom! Acabamento impecável e funciona direitinho.', 'Estou muito satisfeito(a), entrega rápida e produto de primeira.',
            'Custo-benefício imbatível. Já indiquei para os amigos.', 'Amei! Melhor compra que fiz esse mês.', 'Atendimento nota 10 e produto idem.', 'Chegou lacrado, original e funcionando perfeitamente.'],
        4: ['Muito bom, só achei que poderia vir com mais itens na caixa.', 'Bom produto, cumpre o que promete. A entrega demorou um pouco.', 'Gostei bastante, pequenos detalhes de acabamento mas nada grave.',
            'Ótimo custo-benefício, recomendo.', 'Produto bom, embalagem poderia ser melhor.', 'Atendeu bem, só falta um manual mais completo.'],
        3: ['Mediano: funciona, mas esperava um pouco mais pelo preço.', 'Cumpre o básico, nada de especial.', 'Razoável. A cor é diferente da foto.', 'Chegou ok, mas o acabamento é simples.'],
        2: ['Abaixo do esperado, apresentou problema em poucos dias.', 'Não gostei muito, o material parece frágil.', 'Demorou para chegar e o produto é inferior ao anunciado.'],
        1: ['Não funcionou, tive que solicitar a troca.', 'Péssima experiência, produto veio com defeito.', 'Não recomendo, chegou diferente do anunciado.']}
POR_TIPO = {'teclado': ['As teclas têm ótima resposta.', 'A iluminação é linda.', 'Digitar nele é muito confortável.'], 'mouse': ['O sensor é preciso.', 'Muito leve e confortável.', 'Cliques silenciosos.'],
            'headset': ['O som é excelente.', 'Microfone com boa captação.', 'Almofadas confortáveis por horas.'], 'controle': ['Pegada ótima.', 'Compatível com tudo que testei.', 'Gatilhos precisos.'],
            'cabo': ['Carrega rápido.', 'Parece bem resistente.', 'Tamanho ideal.'], 'hub': ['Funciona no notebook sem drivers.', 'Não esquenta.', 'Compacto e prático.'],
            'ssd': ['Notebook ficou muito mais rápido.', 'Velocidade de leitura impressionante.', 'Instalação simples.'], 'monitor': ['Cores vivas e imagem nítida.', 'Ótimo para trabalhar e jogar.', 'Suporte firme.'],
            'relogio': ['A bateria dura bastante.', 'Tela linda e bem visível.', 'Monitora o sono direitinho.'], 'capinha': ['Encaixe perfeito.', 'Protege bem nas quedas.', 'Não amarela.'],
            'webcam': ['Imagem nítida nas reuniões.', 'Plug and play, sem drivers.'], 'caixa_som': ['Graves fortes para o tamanho.', 'Bateria dura o dia todo.'],
            'vestido': ['Caimento lindo.', 'Tecido leve e confortável.', 'O tamanho veio certinho.'], 'camiseta': ['Tecido macio.', 'Não desbotou na lavagem.', 'Modelagem ótima.'],
            'calca': ['Veste super bem.', 'Cós confortável.'], 'saia': ['Linda e fluida.', 'Comprimento ideal.'], 'tenis': ['Muito confortável.', 'Ótimo para o dia a dia.'],
            'bolsa': ['Espaçosa e bonita.', 'Acabamento caprichado.'], 'jaqueta': ['Aquece sem pesar.', 'Corte lindo.']}
RESPOSTAS = ['Olá! Sentimos muito pela experiência. Fale com nosso atendimento para trocarmos o produto sem custo.', 'Obrigado pelo retorno! Vamos melhorar esse ponto. Conte conosco.']


def etapa_avaliacoes(ids):
    for chave, tipos_pop in (('tech', C.T), ('boutique', C.M), ('merc', C.F)):
        loja = ids[chave]
        produtos = api.tudo('loja', '/api/v1/produtos-loja', lojaId=loja)
        ja = sql(f'SELECT COUNT(*) FROM avaliacao_produto WHERE loja_id={loja};').strip()
        if int(ja or 0) > 50:
            print(f'avaliações {chave}: já existem {ja}')
            continue
        ped = sql(f"SELECT id FROM pedido WHERE loja_id={loja} ORDER BY id LIMIT 1;").strip() or '0'
        r = random.Random({'tech': 21, 'boutique': 22, 'merc': 23}[chave])
        cat = {p['nome']: p for p in tipos_pop}
        npessoas = 260 if chave != 'merc' else 80
        # clientes de demonstração
        linhas = []
        sob = ['Silva', 'Santos', 'Oliveira', 'Souza', 'Rodrigues', 'Ferreira', 'Alves', 'Pereira', 'Lima', 'Gomes', 'Costa', 'Ribeiro', 'Martins', 'Carvalho', 'Almeida', 'Lopes', 'Soares', 'Fernandes', 'Vieira', 'Barbosa']
        pri = ['Ana', 'Bruno', 'Carlos', 'Daniela', 'Eduardo', 'Fernanda', 'Gustavo', 'Helena', 'Igor', 'Juliana', 'Kleber', 'Larissa', 'Marcelo', 'Natália', 'Otávio', 'Patrícia', 'Rafael', 'Sabrina', 'Thiago', 'Vanessa', 'Wesley', 'Yara', 'Zeca', 'Bianca', 'Davi', 'Letícia', 'Matheus', 'Camila']
        for i in range(npessoas):
            nm = f'{r.choice(pri)} {r.choice(sob)}'
            linhas.append(f"({loja},{q(nm)},{q(f'av{i}.{chave}@demo.cactus')},NOW(6),NOW(6),'massa-demo','massa-demo')")
        sql('INSERT IGNORE INTO cliente_loja (loja_id,nome,email,data_criacao,data_atualizacao,criado_por,atualizado_por) VALUES ' + ',\n'.join(linhas) + ';')
        cli = [int(x) for x in sql(f"SELECT id FROM cliente_loja WHERE loja_id={loja} AND email LIKE 'av%@demo.cactus' ORDER BY id;").split()]
        rows = []
        sem_av = 0
        for idx, p in enumerate(produtos):
            meta = cat.get(p['nome'], {})
            pop = meta.get('pop', False)
            if idx % 11 == 5:     # alguns produtos ficam sem avaliação
                sem_av += 1
                continue
            n = r.randint(40, min(200, len(cli))) if pop else r.randint(0, 9)
            if chave == 'merc':
                n = r.randint(10, 60) if pop else r.randint(0, 6)
            vies = r.choice([-.08, 0, 0, .05, .1])    # alguns produtos melhores que outros
            pesos = [.04 - vies / 4, .05 - vies / 4, .11, .26 + vies / 4, .54 + vies]
            tipo = meta.get('tipo')
            for c in r.sample(cli, min(n, len(cli))):
                nota = r.choices([1, 2, 3, 4, 5], weights=[max(.005, w) for w in pesos])[0]
                txt = r.choice(BASE[nota])
                if tipo in POR_TIPO and r.random() < .6:
                    txt += ' ' + r.choice(POR_TIPO[tipo])
                if r.random() < .15:
                    txt = None if nota >= 4 else txt
                resp = r.choice(RESPOSTAS) if nota <= 2 and r.random() < .6 else None
                dias = r.randint(1, 120)
                rows.append(f"({loja},{p['id']},{c},{ped},{nota},{q(txt) if txt else 'NULL'},0,{q(resp) if resp else 'NULL'},"
                            f"DATE_SUB(UTC_TIMESTAMP(6),INTERVAL {dias} DAY),DATE_SUB(UTC_TIMESTAMP(6),INTERVAL {dias} DAY),'massa-demo','massa-demo')")
        for i in range(0, len(rows), 400):
            sql('INSERT IGNORE INTO avaliacao_produto (loja_id,produto_loja_id,cliente_loja_id,pedido_id,nota,comentario,oculta,resposta,data_criacao,data_atualizacao,criado_por,atualizado_por) VALUES '
                + ',\n'.join(rows[i:i + 400]) + ';')
        print(f'avaliações {chave}: {len(rows)} geradas, {sem_av} produtos sem avaliação')


# ------------------------------------------------------------------ validação
def validar(ids):
    import urllib.request
    for sub in ('cactus-tech', 'boutique-maria', 'mercadinho-cactus'):
        base = f'/api/v1/vitrine/{sub}'
        prods = api.chamar('loja', 'GET', base + '/produtos', auth=False, params=dict(size=100))[1]
        total = prods.get('totalRegistros')
        itens = prods['conteudo']
        facetas = api.chamar('loja', 'GET', base + '/facetas', auth=False)[1]
        cats = api.chamar('loja', 'GET', base + '/categorias', auth=False)[1]
        ok_img = 0
        for it in itens[:12]:
            imgs = it.get('imagens') or it.get('imagemIds') or []
            iid = (imgs[0] if imgs and isinstance(imgs[0], int) else (imgs[0].get('id') if imgs else None)) if imgs else it.get('imagemPrincipalId')
            if iid:
                try:
                    c = api.chamar('loja', 'GET', f'{base}/imagens/{iid}', auth=False)
                    ok_img += 1 if c[0] == 200 else 0
                except api.Erro:
                    pass
        print(sub, 'produtos:', total, '| categorias raiz:', len(cats), '| facetas:', [a['nome'] for a in facetas.get('atributos', [])][:6],
              '| preço', facetas.get('precoMinimo'), '-', facetas.get('precoMaximo'), '| imagens ok (de 12):', ok_img)
    print('chaves do 1º produto da vitrine:', sorted(itens[0].keys()) if itens else None)
    print(sql("SELECT 'avaliacoes', COUNT(*) FROM avaliacao_produto UNION ALL SELECT CONCAT('pedido ', situacao), COUNT(*) FROM pedido GROUP BY situacao;"))


def main():
    etapas = sys.argv[1:] or ['lojas', 'catalogo', 'cupons', 'pedidos', 'avaliacoes', 'validar']
    entrar()
    ids = {}
    for l in api.tudo('loja', '/api/v1/lojas'):
        ids[{'cactus-tech': 'tech', 'boutique-maria': 'boutique', 'mercadinho-cactus': 'merc'}.get(l['subdominio'], l['subdominio'])] = l['id']
    if 'lojas' in etapas:
        ids = etapa_lojas()
    for e, fn in (('catalogo', etapa_catalogo), ('cupons', etapa_cupons), ('pedidos', etapa_pedidos), ('avaliacoes', etapa_avaliacoes), ('validar', validar)):
        if e in etapas:
            fn(ids)


if __name__ == '__main__':
    main()
