"""Identidade visual (white label) das 3 lojas de demonstração — IDEMPOTENTE (rodar de novo reaplica o mesmo estado).

Uso (a partir de tools/massa-demo):
    set CACTUS_DEMO_USER=<usuário>  e  CACTUS_DEMO_PW_FILE=<arquivo com a senha>   (nunca no código/git)
    python loja_temas.py

Por loja: personalização (slogan, aviso, redes), tema (cores claro/escuro, fonte, estilo de botão/card, seções da home),
logo claro e escuro + favicon (PNG próprios, Pillow), menus de cabeçalho/rodapé, página "Sobre" e blocos de confiança.
Logos são ILUSTRAÇÕES DE DEMONSTRAÇÃO (texto com o nome da loja), a substituir pela marca real do lojista.
"""
import io, os
from PIL import Image, ImageDraw, ImageFont

import api
import loja_massa as M

FD = r'C:\Windows\Fonts'
LOJAS = {
    'cactus-tech': dict(
        nome='Cactus Tech', sufixo='eletrônicos & gamer', fonte_logo=('segoeuib.ttf', 'segoeui.ttf'), forma='arredondada',
        slogan='Tecnologia que acompanha o seu ritmo',
        aviso='Frete grátis acima de R$ 299 · Pix com 5% off', aviso_link='/produtos?ordem=PROMOCOES',
        sobre='A Cactus Tech reúne periféricos, áudio e acessórios gamer das melhores marcas, com garantia e suporte de gente que entende do assunto.',
        whatsapp='11987654321', instagram='cactustech', facebook='cactustech', rodape='Cactus Tech · Tecnologia com garantia e suporte.',
        cores=dict(corPrimaria='#0f766e', corSecundaria='#0f172a', corDestaque='#22d3ee', corFundo='#f8fafc', corTexto='#0f172a',
                   corFundoEscuro='#0b1220', corTextoEscuro='#e2e8f0'),
        estilo=dict(fonte='Inter', raioBorda=8, estiloBotao='ARREDONDADO', estiloCard='BORDA', densidade='COMPACTA', modoTema='AUTOMATICO', colunasGrade=4),
        secoes=['BANNERS', 'CATEGORIAS', 'PROMOCOES', 'DESTAQUES', 'MARCAS', 'BENEFICIOS'],
        menu_cab=[('Lançamentos', '/produtos?ordem=LANCAMENTOS'), ('Ofertas', '/produtos?ordem=PROMOCOES'), ('Sobre', '/p/sobre')],
        menu_rod=[('Sobre a Cactus Tech', '/p/sobre'), ('Todos os produtos', '/produtos'), ('Meus pedidos', '/meus-pedidos')],
        pagina=('sobre', 'Sobre a Cactus Tech',
                'A Cactus Tech nasceu da paixão por tecnologia. Selecionamos teclados, mouses, headsets, monitores e acessórios das melhores marcas, '
                'testamos o que vendemos e entregamos com garantia e rastreio.\n\nNossa promessa: preço justo, produto original e suporte de verdade, '
                'antes e depois da compra.'),
        blocos=[('caminhao', 'Frete grátis acima de R$ 299', 'Entrega rastreada para todo o Brasil'), ('cartao', '12x sem juros', 'Pix com 5% de desconto'),
                ('escudo', 'Garantia de 12 meses', 'Produtos originais com nota fiscal'), ('troca', 'Troca em 7 dias', 'Sem burocracia')]),
    'boutique-maria': dict(
        nome='Boutique Maria', sufixo='moda feminina', fonte_logo=('georgiab.ttf', 'georgiai.ttf'), forma='quadrada',
        slogan='Elegância em cada detalhe',
        aviso='Frete grátis acima de R$ 399 · Troca fácil em 30 dias', aviso_link='/p/trocas-e-devolucoes',
        sobre='Peças atemporais, tecidos nobres e caimento impecável. Moda feminina pensada para mulheres que valorizam o essencial bem feito.',
        whatsapp='11976543210', instagram='boutiquemaria', facebook='boutiquemaria', rodape='Boutique Maria · Moda feminina com assinatura.',
        cores=dict(corPrimaria='#7f1d3a', corSecundaria='#2b1218', corDestaque='#b8860b', corFundo='#fffaf7', corTexto='#2a1a1d',
                   corFundoEscuro='#1a0e12', corTextoEscuro='#f4e9e6'),
        estilo=dict(fonte='Playfair Display', raioBorda=0, estiloBotao='QUADRADO', estiloCard='PLANO', densidade='ESPACOSA', modoTema='AUTOMATICO', colunasGrade=3),
        secoes=['BANNERS', 'DESTAQUES', 'CATEGORIAS', 'PROMOCOES', 'BENEFICIOS'],
        menu_cab=[('Novidades', '/produtos?ordem=LANCAMENTOS'), ('Todas as peças', '/produtos'), ('Nossa história', '/p/sobre')],
        menu_rod=[('Nossa história', '/p/sobre'), ('Trocas e devoluções', '/p/trocas-e-devolucoes'), ('Meus pedidos', '/meus-pedidos')],
        pagina=('sobre', 'Nossa história',
                'A Boutique Maria começou como um pequeno ateliê e cresceu com um propósito: vestir mulheres com elegância e conforto.\n\n'
                'Cada coleção é cuidadosamente curada, com tecidos selecionados e acabamento primoroso. Acreditamos em moda que dura, não que cansa.'),
        blocos=[('escudo', 'Compra segura', 'Seus dados protegidos'), ('troca', 'Troca em 30 dias', 'Sem custo na primeira troca'),
                ('caminhao', 'Frete grátis acima de R$ 399', 'Embalagem para presente'), ('cartao', 'Até 6x sem juros', 'Pix com 5% off')]),
    'mercadinho-cactus': dict(
        nome='Mercadinho Cactus', sufixo='do dia a dia', fonte_logo=('segoeuib.ttf', 'segoeui.ttf'), forma='pilula',
        slogan='Fresquinho e perto de você',
        aviso='Entrega no mesmo dia para pedidos até 14h', aviso_link='/p/entrega',
        sobre='Mercearia, hortifruti e bebidas com preço de vizinhança e entrega rápida. Faça a compra do mês sem sair de casa.',
        whatsapp='11965432109', instagram='mercadinhocactus', facebook='mercadinhocactus', rodape='Mercadinho Cactus · Do dia a dia para a sua mesa.',
        cores=dict(corPrimaria='#15803d', corSecundaria='#14532d', corDestaque='#f97316', corFundo='#f7fcf5', corTexto='#1b3a24',
                   corFundoEscuro='#0e1f14', corTextoEscuro='#e8f5e9'),
        estilo=dict(fonte='Nunito', raioBorda=20, estiloBotao='PILULA', estiloCard='SOMBRA', densidade='CONFORTAVEL', modoTema='AUTOMATICO', colunasGrade=5),
        secoes=['PROMOCOES', 'BANNERS', 'CATEGORIAS', 'BENEFICIOS', 'DESTAQUES'],
        menu_cab=[('Ofertas do dia', '/produtos?ordem=PROMOCOES'), ('Todos os produtos', '/produtos'), ('Como entregamos', '/p/entrega')],
        menu_rod=[('Como entregamos', '/p/entrega'), ('Sobre o Mercadinho', '/p/sobre'), ('Meus pedidos', '/meus-pedidos')],
        pagina=('sobre', 'Sobre o Mercadinho',
                'O Mercadinho Cactus é o mercado do bairro na palma da sua mão. Trabalhamos com produtores locais e marcas conhecidas para '
                'entregar qualidade, frescor e preço justo todos os dias.'),
        paginas_extra=[('entrega', 'Como entregamos',
                        'Pedidos feitos até as 14h chegam no mesmo dia. Depois disso, entregamos na manhã seguinte. '
                        'Você acompanha tudo pelo status do pedido e pode retirar na loja sem custo.')],
        blocos=[('caminhao', 'Entrega no mesmo dia', 'Pedidos até 14h'), ('cartao', 'Pix com 5% off', 'Pagamento na hora'),
                ('pacote', 'Produtos selecionados', 'Qualidade conferida'), ('troca', 'Satisfação garantida', 'Trocamos o que não agradar')]),
}


def _fonte(nome, tam):
    return ImageFont.truetype(os.path.join(FD, nome), tam)


def _rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (1, 3, 5))


def _forma(d, caixa, forma, fill):
    if forma == 'quadrada':
        d.rectangle(caixa, fill=fill)
    elif forma == 'pilula':
        d.rounded_rectangle(caixa, (caixa[3] - caixa[1]) // 2, fill=fill)
    else:
        d.rounded_rectangle(caixa, 44, fill=fill)


def logo_png(cfg, cor, escuro):
    """Logo horizontal 720x200 transparente: marca (monograma) + nome + sufixo. Variante escura: texto claro p/ fundo escuro."""
    w, h, s = 720, 200, 2
    img = Image.new('RGBA', (w * s, h * s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = _rgb(cor)
    marca = tuple(min(255, int(v + (255 - v) * .35)) for v in c) if escuro else c
    _forma(d, (24, 24, 24 + 152 * s, h * s - 24), cfg['forma'], marca)
    d.text((24 + 76 * s, h), cfg['nome'][0].upper(), font=_fonte(cfg['fonte_logo'][0], 190), fill=(255, 255, 255) if not escuro else (15, 23, 42), anchor='mm')
    txt = (245, 247, 250) if escuro else (30, 41, 59)
    d.text((24 + 176 * s, h - 22), cfg['nome'], font=_fonte(cfg['fonte_logo'][0], 104), fill=txt, anchor='lm')
    d.text((24 + 180 * s, h + 74), cfg['sufixo'], font=_fonte(cfg['fonte_logo'][1], 46), fill=marca, anchor='lm')
    buf = io.BytesIO()
    img.resize((w, h), Image.LANCZOS).save(buf, 'PNG', optimize=True)
    return buf.getvalue()


def favicon_png(cfg, cor):
    s = 256
    img = Image.new('RGBA', (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    _forma(d, (8, 8, s - 8, s - 8), cfg['forma'] if cfg['forma'] != 'pilula' else 'arredondada', _rgb(cor))
    d.text((s / 2, s / 2 + 6), cfg['nome'][0].upper(), font=_fonte(cfg['fonte_logo'][0], 170), fill=(255, 255, 255), anchor='mm')
    buf = io.BytesIO()
    img.resize((64, 64), Image.LANCZOS).save(buf, 'PNG', optimize=True)
    return buf.getvalue()


def garantir_pagina(loja_id, slug, titulo, conteudo):
    existente = next((p for p in api.get('loja', '/api/v1/paginas-loja', lojaId=loja_id) if p['slug'] == slug), None)
    corpo = dict(lojaId=loja_id, slug=slug, titulo=titulo, conteudo=conteudo, situacao='ATIVO')
    if existente:
        api.put('loja', f"/api/v1/paginas-loja/{existente['id']}", corpo)
    else:
        api.post('loja', '/api/v1/paginas-loja', corpo)


def garantir_menus(loja_id, posicao, itens):
    """Reconcilia a posição: atualiza por rótulo, cria o que falta, remove o que não está na lista."""
    atuais = [m for m in api.get('loja', '/api/v1/menus-loja', lojaId=loja_id) if m['posicao'] == posicao]
    por_rotulo = {m['rotulo']: m for m in atuais}
    for rotulo, url in itens:
        corpo = dict(lojaId=loja_id, posicao=posicao, rotulo=rotulo, url=url, situacao='ATIVO')
        if rotulo in por_rotulo:
            api.put('loja', f"/api/v1/menus-loja/{por_rotulo[rotulo]['id']}", corpo)
        else:
            api.post('loja', '/api/v1/menus-loja', corpo)
    for rotulo, m in por_rotulo.items():
        if rotulo not in {r for r, _ in itens}:
            api.chamar('loja', 'DELETE', f"/api/v1/menus-loja/{m['id']}")


def aplicar(sub, cfg, lojas):
    lid = lojas[sub]['id']
    cor = cfg['cores']['corPrimaria']
    # 1) marca/textos (a API limpa o que for omitido, então repete as cores principais)
    api.put('loja', f'/api/v1/lojas/{lid}/personalizacao', dict(
        corPrimaria=cor, corSecundaria=cfg['cores']['corSecundaria'], corDestaque=cfg['cores']['corDestaque'], slogan=cfg['slogan'],
        textoAnuncio=cfg['aviso'], sobre=cfg['sobre'], whatsapp=cfg['whatsapp'], instagram=cfg['instagram'], facebook=cfg['facebook'], textoRodape=cfg['rodape']))
    # 2) imagens de marca
    M.enviar('PUT', f'/api/v1/lojas/{lid}/logo', 'logo.png', 'image/png', logo_png(cfg, cor, False))
    M.enviar('PUT', f'/api/v1/lojas/{lid}/marca/logo-escuro', 'logo-escuro.png', 'image/png', logo_png(cfg, cor, True))
    M.enviar('PUT', f'/api/v1/lojas/{lid}/marca/favicon', 'favicon.png', 'image/png', favicon_png(cfg, cor))
    # 3) conteúdo: páginas, menus, blocos de confiança
    slug, titulo, texto = cfg['pagina']
    garantir_pagina(lid, slug, titulo, texto)
    for s, t, c in cfg.get('paginas_extra', []):
        garantir_pagina(lid, s, t, c)
    garantir_menus(lid, 'CABECALHO', cfg['menu_cab'])
    garantir_menus(lid, 'RODAPE', cfg['menu_rod'])
    api.put('loja', f'/api/v1/lojas/{lid}/blocos-confianca', [dict(icone=i, titulo=t, descricao=d) for i, t, d in cfg['blocos']])
    # 4) tema (PUT substitui tudo)
    api.put('loja', f'/api/v1/lojas/{lid}/tema', dict(
        **cfg['cores'], **cfg['estilo'], homeSecoes=[dict(secao=s, ativa=True) for s in cfg['secoes']],
        textoParcelamento='Em até 12x no cartão', avisoTopo=cfg['aviso'], avisoLink=cfg['aviso_link']))
    print('tema aplicado:', sub, '| logo claro+escuro+favicon, menus, páginas, blocos')


def main():
    M.entrar()
    lojas = {l['subdominio']: l for l in api.tudo('loja', '/api/v1/lojas')}
    for sub, cfg in LOJAS.items():
        aplicar(sub, cfg, lojas)


if __name__ == '__main__':
    main()
