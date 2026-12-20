"""Gerador de ILUSTRAÇÕES PRÓPRIAS de produto para a massa de demonstração da loja virtual.

Nada aqui é foto nem cópia de site: cada tipo de produto é desenhado com formas vetoriais (Pillow, supersampling 2x)
sobre fundo cinza-claro de estúdio com sombra suave. São imagens de DEMONSTRAÇÃO, a substituir por fotos reais do lojista.
"""
import io, math, os
from PIL import Image, ImageDraw, ImageFilter, ImageFont

N = 800           # lado final (px); coordenadas de desenho seguem 0..1000
SS = 2            # supersampling
W = N * SS
K = W / 1000.0     # fator coordenada(0..1000) -> px

CORES = {
    'Preto': (30, 32, 38), 'Branco': (244, 245, 247), 'Cinza': (140, 145, 155), 'Grafite': (72, 76, 86),
    'Prata': (196, 200, 208), 'Azul': (37, 99, 235), 'Marinho': (24, 40, 92), 'Vermelho': (220, 38, 38),
    'Verde': (22, 163, 74), 'Rosa': (236, 90, 150), 'Roxo': (124, 58, 237), 'Laranja': (249, 115, 22),
    'Amarelo': (245, 190, 30), 'Bege': (214, 190, 160), 'Off-white': (236, 230, 216), 'Vinho': (124, 29, 55),
    'Caramelo': (181, 112, 60), 'Estampado': (226, 120, 150), 'Jeans': (70, 105, 160), 'Verde-musgo': (84, 100, 60),
    'Ouro': (212, 170, 70), 'Dourado': (212, 170, 70), 'Rosé': (222, 160, 150), 'Turquesa': (13, 148, 136),
}

_FONTES = {}


def fonte(tam, negrito=True):
    chave = (tam, negrito)
    if chave not in _FONTES:
        for caminho in (r'C:\Windows\Fonts\arialbd.ttf' if negrito else r'C:\Windows\Fonts\arial.ttf',
                        r'C:\Windows\Fonts\segoeuib.ttf'):
            if os.path.exists(caminho):
                _FONTES[chave] = ImageFont.truetype(caminho, tam)
                break
        else:
            _FONTES[chave] = ImageFont.load_default()
    return _FONTES[chave]


def rgb(nome):
    return CORES.get(nome, CORES['Cinza'])


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


def claro(c, t=.25):
    return mix(c, (255, 255, 255), t)


def escuro(c, t=.25):
    return mix(c, (0, 0, 0), t)


def luminancia(c):
    return (0.299 * c[0] + 0.587 * c[1] + 0.114 * c[2]) / 255


class Camada:
    """Camada RGBA transparente onde o produto é desenhado em coordenadas 0..1000."""

    def __init__(self):
        self.img = Image.new('RGBA', (W, W), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)

    @staticmethod
    def s(v):
        return v * K

    def _forma(self, desenhar, box, c1, c2, pad=3):
        """Desenha uma forma (máscara local) preenchida com degradê vertical, só na caixa da forma."""
        x0, y0, x1, y1 = [int(self.s(v)) for v in box]
        x0, y0 = max(0, x0 - pad), max(0, y0 - pad)
        x1, y1 = min(W, x1 + pad), min(W, y1 + pad)
        w, h = max(1, x1 - x0), max(1, y1 - y0)
        m = Image.new('L', (w, h), 0)
        desenhar(ImageDraw.Draw(m), x0, y0)
        g = Image.new('RGB', (1, h))
        for y in range(h):
            g.putpixel((0, y), mix(c1, c2, y / max(1, h - 1)))
        camada = g.resize((w, h)).convert('RGBA')
        camada.putalpha(m)
        reg = self.img.crop((x0, y0, x1, y1))
        reg.alpha_composite(camada)
        self.img.paste(reg, (x0, y0))
        self.d = ImageDraw.Draw(self.img)

    def rr(self, x0, y0, x1, y1, r, cor, grad=0.22, borda=None):
        S = self.s
        self._forma(lambda d, ox, oy: d.rounded_rectangle([S(x0) - ox, S(y0) - oy, S(x1) - ox, S(y1) - oy], S(r), fill=255),
                    (x0, y0, x1, y1), claro(cor, grad), escuro(cor, grad))
        if borda:
            self.d.rounded_rectangle([S(x0), S(y0), S(x1), S(y1)], S(r), outline=borda, width=SS)

    def ell(self, x0, y0, x1, y1, cor, grad=0.22, borda=None):
        S = self.s
        self._forma(lambda d, ox, oy: d.ellipse([S(x0) - ox, S(y0) - oy, S(x1) - ox, S(y1) - oy], fill=255),
                    (x0, y0, x1, y1), claro(cor, grad), escuro(cor, grad))
        if borda:
            self.d.ellipse([S(x0), S(y0), S(x1), S(y1)], outline=borda, width=SS)

    def poly(self, pts, cor, grad=0.18, borda=None):
        S = self.s
        xs, ys = [p[0] for p in pts], [p[1] for p in pts]
        self._forma(lambda d, ox, oy: d.polygon([(S(x) - ox, S(y) - oy) for x, y in pts], fill=255),
                    (min(xs), min(ys), max(xs), max(ys)), claro(cor, grad), escuro(cor, grad))
        if borda:
            P = [(S(x), S(y)) for x, y in pts]
            self.d.line(P + [P[0]], fill=borda, width=SS * 2, joint='curve')

    def linha(self, pts, cor, larg):
        P = [(self.s(x), self.s(y)) for x, y in pts]
        self.d.line(P, fill=cor, width=int(self.s(larg)), joint='curve')
        for p in (P[0], P[-1]):
            r = self.s(larg) / 2
            self.d.ellipse([p[0] - r, p[1] - r, p[0] + r, p[1] + r], fill=cor)

    def arco(self, box, ini, fim, cor, larg):
        self.d.arc([self.s(v) for v in box], ini, fim, fill=cor, width=int(self.s(larg)))

    def texto(self, x, y, txt, tam, cor, centro=True):
        f = fonte(int(self.s(tam)))
        self.d.text((self.s(x), self.s(y)), txt, font=f, fill=cor, anchor='mm' if centro else 'lm')

    def brilho(self, x0, y0, x1, y1, r, alfa=70):
        """Reflexo suave (faixa branca translúcida) restrito ao que já foi desenhado."""
        X0, Y0, X1, Y1 = [int(self.s(v)) for v in (x0, y0, x1, y1)]
        reg = self.img.crop((X0, Y0, X1, Y1))
        ov = Image.new('RGBA', reg.size, (0, 0, 0, 0))
        ImageDraw.Draw(ov).rounded_rectangle([0, 0, reg.width - 1, reg.height - 1], self.s(r), fill=(255, 255, 255, alfa))
        ov.putalpha(Image.composite(ov.getchannel('A'), Image.new('L', reg.size, 0), reg.getchannel('A')))
        reg.alpha_composite(ov)
        self.img.paste(reg, (X0, Y0))
        self.d = ImageDraw.Draw(self.img)

    def brilho_cor(self, cx, cy, raio, cor, alfa=150):
        R = int(self.s(raio) * 2)
        X0, Y0 = int(self.s(cx)) - R, int(self.s(cy)) - R
        ov = Image.new('RGBA', (2 * R, 2 * R), (0, 0, 0, 0))
        ImageDraw.Draw(ov).ellipse([R / 2, R / 2, 1.5 * R, 1.5 * R], fill=cor + (alfa,))
        ov = ov.filter(ImageFilter.GaussianBlur(self.s(raio) / 2.2))
        # só no que fica atrás do desenho? aqui sobre ele, mas fraco
        ax0, ay0 = max(0, X0), max(0, Y0)
        reg = self.img.crop((ax0, ay0, min(W, X0 + 2 * R), min(W, Y0 + 2 * R)))
        reg.alpha_composite(ov.crop((ax0 - X0, ay0 - Y0, ax0 - X0 + reg.width, ay0 - Y0 + reg.height)))
        self.img.paste(reg, (ax0, ay0))
        self.d = ImageDraw.Draw(self.img)


# ---------------------------------------------------------------- tecnologia

def teclado(c, cor, extra):
    """extra: 'compacto' (60%), 'tkl', 'completo'; cor = cor do corpo; accent = cor das teclas de destaque."""
    acc = extra.get('accent', (13, 148, 136))
    modo = extra.get('modo', 'tkl')
    largura = {'compacto': 640, 'tkl': 800, 'completo': 900}[modo]
    x0 = 500 - largura / 2
    c.rr(x0, 330, x0 + largura, 690, 28, escuro(cor, .1))
    c.rr(x0 + 8, 338, x0 + largura - 8, 682, 22, cor, grad=.1)
    linhas = 5 if modo != 'compacto' else 5
    tecla = 44 if modo == 'completo' else 48
    gap = 6
    ncol = {'compacto': 13, 'tkl': 15, 'completo': 18}[modo]
    area_w = largura - 40
    passo = area_w / ncol
    claro_tecla = claro(cor, .22) if luminancia(cor) < .5 else escuro(cor, .06)
    for r in range(linhas):
        y = 352 + r * ((330 - 20) / linhas) + 4
        h = 50
        cols = ncol if r < 4 else ncol - 4
        xi = x0 + 20 + (0 if r < 4 else passo * 2)
        k = 0
        while k < cols:
            w = passo - gap
            if r == 4 and k == 0:
                w = passo * 6 - gap
                span = 6
            else:
                span = 1
            xk = xi + k * passo
            col = claro_tecla
            if (r == 0 and k == 0) or (r == 1 and k in (2,)) or (r == 2 and k in (1, 2, 3) and k != 2):
                col = acc
            c.rr(xk, y, xk + w, y + h, 7, col, grad=.14)
            k += span
    c.rr(x0 + 40, 680, x0 + largura - 40, 690, 5, acc, grad=0)


def mouse(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    c.rr(360, 190, 640, 820, 140, escuro(cor, .1))
    c.rr(366, 196, 634, 800, 134, cor, grad=.16)
    c.rr(496, 196, 504, 470, 3, escuro(cor, .45), grad=0)       # divisão dos botões
    c.rr(472, 260, 528, 380, 26, acc, grad=.3)                  # roda
    c.rr(486, 280, 514, 340, 12, escuro(acc, .4), grad=0)
    c.rr(380, 460, 440, 520, 20, claro(cor, .2), grad=.1)
    c.brilho(380, 210, 470, 460, 60, 45)
    c.rr(400, 780, 600, 794, 7, acc, grad=0)


def headset(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    c.arco((250, 130, 750, 650), 180, 360, escuro(cor, .2), 60)
    c.arco((262, 142, 738, 640), 190, 350, cor, 36)
    c.arco((330, 185, 670, 560), 205, 335, acc, 14)
    for lado in (0, 1):
        x = 215 if lado == 0 else 625
        c.rr(x, 360, x + 160, 700, 70, escuro(cor, .1))
        c.rr(x + (22 if lado == 0 else 10), 380, x + (150 if lado == 0 else 138), 680, 55, cor, grad=.14)
        c.ell(x + (45 if lado == 0 else 25), 470, x + (125 if lado == 0 else 105), 590, acc, grad=.2)
        c.ell(x + (60 if lado == 0 else 40), 485, x + (110 if lado == 0 else 90), 575, escuro(acc, .35), grad=.1)
    if extra.get('mic', True):
        c.linha([(240, 640), (210, 760), (300, 830)], escuro(cor, .3), 16)
        c.ell(285, 810, 335, 860, acc, grad=.25)


def controle(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    c.ell(130, 440, 400, 860, escuro(cor, .1))
    c.ell(600, 440, 870, 860, escuro(cor, .1))
    c.rr(190, 330, 810, 700, 150, cor, grad=.15)
    c.ell(140, 450, 390, 840, cor, grad=.14)
    c.ell(610, 450, 860, 840, cor, grad=.14)
    c.rr(230, 290, 380, 345, 24, escuro(cor, .25))
    c.rr(620, 290, 770, 345, 24, escuro(cor, .25))
    # direcional
    c.rr(262, 440, 338, 560, 14, escuro(cor, .55), grad=.1)
    c.rr(232, 470, 368, 530, 14, escuro(cor, .55), grad=.1)
    # botões
    cores_b = [(250, 200, 40), (60, 160, 90), (220, 60, 60), (60, 110, 220)] if extra.get('botoes_cor', True) else [escuro(cor, .4)] * 4
    for (bx, by), cb in zip([(660, 470), (700, 430), (740, 470), (700, 510)], cores_b):
        c.ell(bx - 26, by - 26, bx + 26, by + 26, cb, grad=.25)
    # analógicos
    for sx, sy in ((400, 580), (600, 580)):
        c.ell(sx - 56, sy - 56, sx + 56, sy + 56, escuro(cor, .55))
        c.ell(sx - 42, sy - 42, sx + 42, sy + 42, escuro(cor, .25), grad=.3)
    c.ell(470, 450, 530, 510, acc, grad=.25)


def cabo(c, cor, extra):
    fio = cor
    pts = []
    for i in range(0, 101):
        t = i / 100
        x = 230 + 540 * t
        y = 500 + 150 * math.sin(t * math.pi * 2.1 + .4) * (1 - .3 * t)
        pts.append((x, y))
    c.linha(pts, escuro(fio, .3), 30)
    c.linha(pts, fio, 22)
    c.linha([(x, y - 5) for x, y in pts], claro(fio, .3), 7)
    tipo = extra.get('tipo', 'usbc')
    # conector esquerdo (USB-C)
    x, y = pts[0]
    c.rr(x - 90, y - 38, x - 10, y + 38, 14, (45, 48, 54))
    c.rr(x - 150, y - 26, x - 80, y + 26, 22, (205, 208, 214), grad=.25)
    c.rr(x - 130, y - 10, x - 100, y + 10, 8, (60, 62, 70), grad=0)
    x, y = pts[-1]
    if tipo == 'hdmi':
        c.rr(x + 10, y - 44, x + 100, y + 44, 14, (45, 48, 54))
        c.poly([(x + 95, y - 30), (x + 170, y - 30), (x + 170, y + 8), (x + 150, y + 30), (x + 95, y + 30)], (205, 208, 214), grad=.25)
    elif tipo == 'lightning':
        c.rr(x + 10, y - 38, x + 100, y + 38, 14, (45, 48, 54))
        c.rr(x + 90, y - 22, x + 170, y + 22, 8, (205, 208, 214), grad=.25)
    else:
        c.rr(x + 10, y - 38, x + 100, y + 38, 14, (45, 48, 54))
        c.rr(x + 90, y - 30, x + 175, y + 30, 6, (205, 208, 214), grad=.25)
        c.rr(x + 110, y - 14, x + 160, y - 4, 2, (60, 62, 70), grad=0)
        c.rr(x + 110, y + 4, x + 160, y + 14, 2, (60, 62, 70), grad=0)


def hub(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    c.linha([(500, 420), (500, 300), (620, 210), (780, 200)], escuro(cor, .4), 20)
    c.rr(780, 170, 890, 230, 14, (205, 208, 214), grad=.25)
    c.rr(130, 420, 870, 640, 46, escuro(cor, .1))
    c.rr(138, 428, 862, 628, 40, cor, grad=.14)
    n = extra.get('portas', 4)
    larg = 560 / n
    for i in range(n):
        x = 220 + i * (560 / n) + 10
        c.rr(x, 490, x + larg - 40, 560, 8, (24, 26, 30), grad=.1)
        c.rr(x + 10, 508, x + larg - 50, 528, 3, (70, 74, 84), grad=0)
    c.ell(840, 440, 852, 452, acc, grad=0)


def capinha(c, cor, extra):
    c.rr(300, 130, 700, 880, 70, escuro(cor, .22))
    c.rr(312, 142, 688, 868, 60, cor, grad=.12)
    c.rr(330, 160, 520, 340, 40, escuro(cor, .35), grad=.1)      # módulo da câmera
    for cx, cy in ((385, 215), (465, 215), (425, 290)):
        c.ell(cx - 34, cy - 34, cx + 34, cy + 34, (30, 32, 38), grad=.2)
        c.ell(cx - 18, cy - 18, cx + 18, cy + 18, (70, 90, 130), grad=.35)
    c.ell(560, 175, 600, 215, escuro(cor, .15), grad=.2)
    c.rr(692, 300, 700, 380, 4, escuro(cor, .4), grad=0)
    c.rr(692, 420, 700, 540, 4, escuro(cor, .4), grad=0)
    c.brilho(330, 400, 420, 820, 40, 38)
    c.ell(458, 555, 542, 639, claro(cor, .15), grad=.1, borda=escuro(cor, .25))


def monitor(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    c.rr(120, 200, 880, 640, 22, (22, 24, 28))
    # tela com "wallpaper"
    tela = Image.new('RGB', (1, 1))
    c.rr(138, 216, 862, 624, 10, (14, 22, 52), grad=.0)
    c.poly([(138, 520), (330, 400), (520, 500), (700, 360), (862, 470), (862, 624), (138, 624)], mix(acc, (10, 20, 50), .55), grad=.2)
    c.poly([(138, 570), (300, 480), (480, 560), (680, 440), (862, 540), (862, 624), (138, 624)], mix(acc, (10, 20, 50), .25), grad=.2)
    c.ell(690, 250, 770, 330, (255, 235, 180), grad=.1)
    c.brilho(140, 218, 520, 330, 8, 26)
    c.poly([(450, 640), (550, 640), (575, 790), (425, 790)], escuro(cor, .1), grad=.2)
    c.ell(300, 770, 700, 850, escuro(cor, .1), grad=.2)
    c.rr(300, 760, 700, 800, 20, cor, grad=.25)
    c.ell(492, 626, 508, 636, acc, grad=0)


def ssd(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    capac = extra.get('capacidade', '1TB')
    c.rr(190, 270, 810, 720, 34, escuro(cor, .15))
    c.rr(198, 278, 802, 712, 28, cor, grad=.18)
    c.rr(198, 278, 802, 340, 28, acc, grad=.25)
    c.texto(500, 310, 'NVMe  PCIe 4.0', 30, (255, 255, 255))
    c.texto(500, 500, capac, 130, claro(cor, .85) if luminancia(cor) < .5 else escuro(cor, .6))
    c.texto(500, 610, 'SOLID STATE DRIVE', 34, claro(cor, .6) if luminancia(cor) < .5 else escuro(cor, .45))
    c.rr(230, 650, 770, 668, 4, mix(cor, (255, 255, 255), .25), grad=0)
    c.rr(270, 700, 730, 712, 4, (205, 208, 214), grad=.1)


def webcam(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    c.rr(430, 590, 570, 700, 24, escuro(cor, .1))
    c.rr(300, 690, 700, 760, 30, escuro(cor, .2))
    c.ell(250, 190, 750, 690, escuro(cor, .1))
    c.ell(268, 208, 732, 672, cor, grad=.16)
    c.ell(330, 270, 670, 610, (24, 26, 32), grad=.12)
    c.ell(370, 310, 630, 570, (36, 40, 62), grad=.3)
    c.ell(420, 360, 580, 520, (60, 80, 140), grad=.4)
    c.ell(460, 400, 500, 440, (190, 205, 240), grad=.1)
    c.ell(485, 228, 515, 258, acc, grad=0)
    c.brilho(300, 230, 480, 420, 90, 36)


def caixa_som(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    c.rr(130, 380, 870, 700, 150, escuro(cor, .2))
    c.rr(140, 390, 860, 690, 140, cor, grad=.14)
    for i in range(6):
        for j in range(18):
            x, y = 235 + j * 29, 440 + i * 31
            c.ell(x, y, x + 12, y + 12, escuro(cor, .45), grad=0)
    c.rr(400, 410, 600, 424, 7, acc, grad=0)
    c.ell(470, 640, 530, 680, acc, grad=.2)
    c.ell(485, 653, 515, 667, claro(acc, .4), grad=0)
    c.brilho(150, 395, 500, 480, 60, 28)


def relogio(c, cor, extra):
    acc = extra.get('accent', (13, 148, 136))
    pulseira = extra.get('pulseira', cor)
    c.rr(380, 90, 620, 400, 60, escuro(pulseira, .2))
    c.rr(380, 600, 620, 910, 60, escuro(pulseira, .2))
    for y in (180, 250, 700, 770):
        c.ell(486, y, 514, y + 28, escuro(pulseira, .5), grad=0)
    c.rr(285, 285, 715, 715, 100, (206, 209, 216), grad=.3)
    c.rr(300, 300, 700, 700, 88, (14, 16, 22), grad=.05)
    c.rr(318, 318, 682, 682, 74, mix(acc, (10, 14, 24), .72), grad=.2)
    c.arco((345, 345, 655, 655), 130, 300, acc, 14)
    c.arco((345, 345, 655, 655), 330, 410, (250, 200, 60), 14)
    c.texto(500, 470, '10:09', 110, (240, 244, 248))
    c.texto(500, 570, 'QUI 19', 42, claro(acc, .5))
    c.rr(716, 440, 740, 520, 9, (170, 174, 182), grad=.2)
    c.brilho(318, 318, 520, 420, 60, 30)


# ---------------------------------------------------------------- moda

def estampa(c, cor, pontos, tipo, caixa):
    """Estampas simples dentro de uma caixa: 'liso', 'listras', 'floral', 'bolinhas'."""
    x0, y0, x1, y1 = caixa
    if tipo == 'listras':
        for i in range(int(y0), int(y1), 36):
            c.linha([(x0 + 20, i), (x1 - 20, i)], escuro(cor, .18) if luminancia(cor) > .5 else claro(cor, .22), 12)
    elif tipo == 'floral':
        import random
        rnd = random.Random(7)
        for _ in range(26):
            x, y = rnd.uniform(x0 + 30, x1 - 30), rnd.uniform(y0, y1)
            for a in range(0, 360, 72):
                px, py = x + 18 * math.cos(math.radians(a)), y + 18 * math.sin(math.radians(a))
                c.ell(px - 11, py - 11, px + 11, py + 11, (250, 235, 240) if luminancia(cor) < .7 else (200, 60, 90), grad=.05)
            c.ell(x - 7, y - 7, x + 7, y + 7, (245, 190, 40), grad=0)
    elif tipo == 'bolinhas':
        for yy in range(int(y0), int(y1), 44):
            for xx in range(int(x0) + (22 if (yy // 44) % 2 else 0), int(x1), 44):
                c.ell(xx, yy, xx + 14, yy + 14, claro(cor, .5) if luminancia(cor) < .6 else escuro(cor, .3), grad=0)


def _recorte(c, pontos_poly, ref):
    """Aplica o desenho já feito apenas dentro do polígono (para estampas)."""


def vestido(c, cor, extra):
    est = extra.get('estampa', 'liso')
    corpo = [(430, 120), (570, 120), (585, 330), (700, 880), (300, 880), (415, 330)]
    c.linha([(445, 80), (430, 160)], escuro(cor, .2), 16)
    c.linha([(555, 80), (570, 160)], escuro(cor, .2), 16)
    c.poly([(415, 120), (585, 120), (590, 330), (410, 330)], cor, grad=.1)
    c.poly([(410, 320), (590, 320), (730, 890), (270, 890)], cor, grad=.16)
    c.rr(408, 318, 592, 345, 8, escuro(cor, .25), grad=.1)
    c.arco((430, 80, 570, 220), 0, 180, escuro(cor, .3), 6)
    for x in range(330, 700, 55):
        c.linha([(500 + (x - 500) * .12, 345), (x, 880)], escuro(cor, .1), 3)
    if est != 'liso':
        antes = c.img.copy()
        estampa(c, cor, None, est, (290, 120, 710, 880))
        # recorta: mantém estampa apenas onde havia roupa
        mask = antes.getchannel('A')
        c.img.putalpha(mask)
        c.d = ImageDraw.Draw(c.img)


def camiseta(c, cor, extra):
    est = extra.get('estampa', 'liso')
    mangas = extra.get('mangas', 'curta')
    ml = 200 if mangas == 'curta' else 640
    corpo = [(390, 150), (610, 150), (680, 190 if mangas == 'curta' else 190), (870 if mangas == 'curta' else 880, ml if mangas == 'curta' else 740),
             (780 if mangas == 'curta' else 800, ml + 70 if mangas == 'curta' else 790), (690, 300 if mangas == 'curta' else 400), (690, 840), (310, 840), (310, 300 if mangas == 'curta' else 400),
             (220 if mangas == 'curta' else 200, ml + 70 if mangas == 'curta' else 790), (130 if mangas == 'curta' else 120, ml if mangas == 'curta' else 740), (320, 190)]
    if mangas == 'curta':
        corpo = [(400, 140), (600, 140), (700, 185), (880, 360), (790, 440), (690, 340), (690, 850), (310, 850), (310, 340), (210, 440), (120, 360), (300, 185)]
    else:
        corpo = [(400, 140), (600, 140), (700, 185), (900, 700), (800, 740), (690, 420), (690, 850), (310, 850), (310, 420), (200, 740), (100, 700), (300, 185)]
    c.poly(corpo, cor, grad=.16)
    c.ell(410, 100, 590, 230, escuro(cor, .35), grad=.1)
    c.ell(420, 100, 580, 205, (240, 242, 245) if False else escuro(cor, .5), grad=0)
    if est != 'liso':
        antes = c.img.copy()
        estampa(c, cor, None, est, (300, 230, 700, 850))
        c.img.putalpha(antes.getchannel('A'))
        c.d = ImageDraw.Draw(c.img)
    c.brilho(330, 260, 420, 800, 40, 30)


def calca(c, cor, extra):
    c.poly([(330, 110), (670, 110), (700, 260), (780, 900), (560, 900), (500, 400), (440, 900), (220, 900), (300, 260)], cor, grad=.16)
    c.rr(326, 108, 674, 160, 12, escuro(cor, .22), grad=.1)
    for x in (400, 440, 560, 600):
        c.rr(x - 8, 108, x + 8, 160, 3, escuro(cor, .45), grad=0)
    c.linha([(500, 160), (500, 400)], escuro(cor, .35), 6)
    c.arco((420, 190, 520, 340), 70, 180, escuro(cor, .3), 4)
    c.arco((480, 190, 580, 340), 0, 110, escuro(cor, .3), 4)
    c.linha([(340, 200), (260, 880)], escuro(cor, .12), 4)
    c.linha([(660, 200), (740, 880)], escuro(cor, .12), 4)


def saia(c, cor, extra):
    est = extra.get('estampa', 'liso')
    c.poly([(380, 200), (620, 200), (790, 780), (210, 780)], cor, grad=.16)
    c.rr(376, 190, 624, 250, 12, escuro(cor, .22), grad=.1)
    for x in range(260, 760, 45):
        c.linha([(500 + (x - 500) * .45, 255), (x, 775)], escuro(cor, .1), 3)
    if est != 'liso':
        antes = c.img.copy()
        estampa(c, cor, None, est, (210, 200, 790, 780))
        c.img.putalpha(antes.getchannel('A'))
        c.d = ImageDraw.Draw(c.img)


def tenis(c, cor, extra):
    acc = extra.get('accent', (255, 255, 255))
    c.poly([(150, 560), (300, 520), (430, 380), (520, 390), (620, 470), (860, 540), (880, 640), (150, 640)], cor, grad=.16)
    c.poly([(300, 520), (360, 430), (430, 380), (520, 390), (500, 470), (420, 520)], claro(cor, .15), grad=.1)
    c.rr(120, 620, 900, 720, 40, (246, 246, 248), grad=.1)
    c.rr(120, 690, 900, 720, 14, (200, 202, 208), grad=0)
    for i, (x, y) in enumerate([(430, 440), (490, 470), (550, 500), (610, 520)]):
        c.linha([(x - 28, y + 20), (x + 28, y - 10)], (250, 250, 250), 9)
    c.poly([(150, 560), (230, 540), (260, 620), (150, 640)], escuro(cor, .22), grad=.1)
    c.linha([(300, 600), (800, 600)], acc, 10)
    c.ell(240, 450, 300, 510, claro(cor, .2), grad=.1)


def bolsa(c, cor, extra):
    c.arco((330, 140, 670, 520), 180, 360, escuro(cor, .35), 26)
    c.poly([(220, 360), (780, 360), (850, 860), (150, 860)], cor, grad=.16)
    c.rr(215, 345, 785, 420, 14, escuro(cor, .12), grad=.2)
    c.ell(480, 440, 520, 480, (212, 170, 70), grad=.3)
    c.rr(430, 600, 570, 700, 20, escuro(cor, .22), grad=.1)
    c.rr(480, 640, 520, 670, 6, (212, 170, 70), grad=.3)
    c.linha([(200, 430), (240, 840)], escuro(cor, .12), 4)
    c.linha([(800, 430), (760, 840)], escuro(cor, .12), 4)


def jaqueta(c, cor, extra):
    c.poly([(380, 130), (620, 130), (700, 175), (890, 720), (790, 760), (690, 460), (690, 860), (310, 860), (310, 460), (210, 760), (110, 720), (300, 175)], cor, grad=.16)
    c.poly([(380, 130), (500, 300), (440, 330)], escuro(cor, .25), grad=.1)
    c.poly([(620, 130), (500, 300), (560, 330)], escuro(cor, .25), grad=.1)
    c.linha([(500, 300), (500, 855)], escuro(cor, .45), 8)
    for y in range(380, 840, 80):
        c.ell(488, y, 512, y + 24, (212, 170, 70), grad=.25)
    c.rr(340, 640, 450, 700, 8, escuro(cor, .2), grad=.1)
    c.rr(550, 640, 660, 700, 8, escuro(cor, .2), grad=.1)


# ---------------------------------------------------------------- alimentos

def caixinha(c, cor, extra):
    rotulo = extra.get('rotulo', 'CEREAL')
    c.rr(270, 130, 730, 880, 20, cor, grad=.12)
    c.poly([(730, 130), (800, 170), (800, 850), (730, 880)], escuro(cor, .3), grad=.1)
    c.rr(300, 230, 700, 560, 24, (255, 255, 255), grad=0)
    c.ell(380, 270, 620, 510, mix(cor, (255, 220, 120), .6), grad=.2)
    c.texto(500, 640, rotulo, 62, (255, 255, 255))
    c.texto(500, 720, 'Cactus Mercado', 34, claro(cor, .7))


def garrafa(c, cor, extra):
    rotulo = extra.get('rotulo', 'SUCO')
    c.rr(440, 90, 560, 170, 14, (40, 44, 50))
    c.poly([(450, 160), (550, 160), (570, 300), (680, 400), (680, 860), (320, 860), (320, 400), (430, 300)], mix(cor, (255, 255, 255), .35), grad=.25)
    c.rr(320, 520, 680, 760, 6, cor, grad=.1)
    c.texto(500, 620, rotulo, 66, (255, 255, 255))
    c.texto(500, 700, '1 litro', 36, claro(cor, .7))
    c.brilho(340, 410, 400, 840, 30, 70)


def lata(c, cor, extra):
    rotulo = extra.get('rotulo', 'LATA')
    c.rr(330, 160, 670, 860, 28, (200, 204, 210), grad=.3)
    c.rr(330, 230, 670, 790, 6, cor, grad=.18)
    c.ell(330, 130, 670, 200, (214, 217, 223), grad=.3)
    c.ell(355, 145, 645, 185, (172, 176, 184), grad=.2)
    c.texto(500, 440, rotulo, 70, (255, 255, 255))
    c.texto(500, 540, '350 ml', 40, claro(cor, .7))
    c.brilho(350, 240, 410, 780, 30, 70)


def pacote(c, cor, extra):
    rotulo = extra.get('rotulo', 'ARROZ')
    c.poly([(290, 150), (710, 150), (730, 860), (270, 860)], cor, grad=.15)
    for x in range(300, 710, 18):
        c.linha([(x, 150), (x, 188)], escuro(cor, .25), 3)
        c.linha([(x, 822), (x, 860)], escuro(cor, .25), 3)
    c.ell(340, 270, 660, 520, (255, 248, 236), grad=.05)
    c.ell(400, 320, 600, 470, mix(cor, (255, 220, 140), .5), grad=.2)
    c.texto(500, 610, rotulo, 70, (255, 255, 255))
    c.texto(500, 700, '5 kg', 44, claro(cor, .7))


def frasco(c, cor, extra):
    rotulo = extra.get('rotulo', 'MEL')
    c.rr(370, 120, 630, 220, 18, (60, 64, 70), grad=.2)
    c.rr(300, 210, 700, 860, 70, mix(cor, (255, 255, 255), .1), grad=.22)
    c.rr(300, 400, 700, 740, 10, (252, 246, 232), grad=0)
    c.texto(500, 540, rotulo, 72, escuro(cor, .1))
    c.texto(500, 640, 'Natural', 38, escuro(cor, .1))
    c.brilho(330, 250, 390, 820, 30, 50)


DESENHO = dict(teclado=teclado, mouse=mouse, headset=headset, controle=controle, cabo=cabo, hub=hub, capinha=capinha,
               monitor=monitor, ssd=ssd, webcam=webcam, caixa_som=caixa_som, relogio=relogio,
               vestido=vestido, camiseta=camiseta, calca=calca, saia=saia, tenis=tenis, bolsa=bolsa, jaqueta=jaqueta,
               caixinha=caixinha, garrafa=garrafa, lata=lata, pacote=pacote, frasco=frasco)


# ---------------------------------------------------------------- composição

def fundo(tom=0, matiz=None):
    """Fundo de estúdio: cinza-claro com degradê radial suave."""
    base = (243, 244, 246) if matiz is None else mix((243, 244, 246), matiz, .12)
    borda = (219, 222, 227) if matiz is None else mix((219, 222, 227), matiz, .22)
    g = Image.radial_gradient('L').resize((W, W))        # 0 no centro, 255 nas bordas
    g = g.point(lambda v: int(v * .9))
    f = Image.composite(Image.new('RGB', (W, W), borda), Image.new('RGB', (W, W), base), g)
    # chão: faixa ligeiramente mais clara embaixo dá noção de mesa
    return f


def renderizar(tipo, cor_nome, visao=0, extra=None, nome=None):
    """Devolve bytes JPEG (N x N). visao: 0 hero, 1 inclinado, 2 detalhe, 3 fundo colorido, 4 composição, 5 ficha."""
    extra = dict(extra or {})
    cor = rgb(cor_nome)
    extra.setdefault('accent', (13, 148, 136))
    camada = Camada()
    DESENHO[tipo](camada, cor, extra)
    obj = camada.img
    escala, ang, dx, dy, matiz = 1.0, 0, 0, 0, None
    if visao == 1:
        escala, ang, dx, dy = .92, -14, -10, -10
    elif visao == 2:
        escala, ang, dx, dy = 1.55, 0, -130, -90
    elif visao == 3:
        escala, ang, matiz = .9, 8, extra['accent']
    elif visao == 4:
        escala, ang, dx, dy = .8, 0, 0, 20
    elif visao == 5:
        escala, ang, dx, dy = .66, 0, 0, -110
    if ang:
        obj = obj.rotate(ang, resample=Image.BILINEAR, center=(W // 2, W // 2))
    if escala != 1:
        lado = int(W * escala)
        obj = obj.resize((lado, lado), Image.LANCZOS)
        tela = Image.new('RGBA', (W, W), (0, 0, 0, 0))
        tela.paste(obj, ((W - lado) // 2 + int(dx * K), (W - lado) // 2 + int(dy * K)))
        obj = tela
    elif dx or dy:
        tela = Image.new('RGBA', (W, W), (0, 0, 0, 0))
        tela.paste(obj, (int(dx * K), int(dy * K)))
        obj = tela
    img = fundo(0, matiz).convert('RGBA')
    if visao == 3:
        d = ImageDraw.Draw(img)
        ac = extra['accent']
        d.ellipse([W * .16, W * .14, W * .84, W * .82], fill=ac + (46,))
    # sombra suave projetada (calculada em 1/4 da resolução: rápido e já é desfocada mesmo)
    q = 4
    pq = (W // q, W // q)
    alfa_q = obj.getchannel('A').resize(pq, Image.BILINEAR)
    caixa = alfa_q.getbbox()
    if caixa:
        sh = Image.new('L', pq, 0)
        recorte = alfa_q.crop(caixa).resize((caixa[2] - caixa[0], max(2, int((caixa[3] - caixa[1]) * .16))))
        sh.paste(recorte, (caixa[0], caixa[3] - recorte.height // 2))
        sh = sh.filter(ImageFilter.GaussianBlur(W / q * .018)).point(lambda v: int(v * .55)).resize((W, W), Image.BILINEAR)
        cs = Image.new('RGBA', (W, W), (40, 45, 60, 0))
        cs.putalpha(sh)
        img.alpha_composite(cs)
        s2 = Image.new('L', pq, 0)
        s2.paste(alfa_q, (0, max(1, int(W / q * .012))))
        s2 = s2.filter(ImageFilter.GaussianBlur(W / q * .012)).point(lambda v: int(v * .24)).resize((W, W), Image.BILINEAR)
        cs2 = Image.new('RGBA', (W, W), (40, 45, 60, 0))
        cs2.putalpha(s2)
        img.alpha_composite(cs2)
    img.alpha_composite(obj)
    if visao == 5 and nome:
        d = ImageDraw.Draw(img)
        d.text((W / 2, W * .86), nome[:34], font=fonte(SS * 44), fill=(52, 58, 70), anchor='mm')
        d.text((W / 2, W * .92), 'Ilustração de demonstração', font=fonte(SS * 26, False), fill=(130, 136, 148), anchor='mm')
    out = img.convert('RGB').resize((N, N), Image.LANCZOS)
    buf = io.BytesIO()
    out.save(buf, 'JPEG', quality=88, optimize=True)
    return buf.getvalue()


def logo(texto, cor_hex, sufixo='', claro_fundo=True):
    """Logotipo horizontal PNG 720x200 (ícone arredondado com monograma + marca)."""
    cor = tuple(int(cor_hex[i:i + 2], 16) for i in (1, 3, 5))
    w, h = 720 * 2, 200 * 2
    img = Image.new('RGBA', (w, h), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle([20, 20, 180 * 2 - 20, h - 20], 70, fill=cor)
    d.rounded_rectangle([20, 20, 180 * 2 - 20, h // 2], 70, fill=claro(cor, .12))
    d.rounded_rectangle([20, h // 2 - 30, 180 * 2 - 20, h // 2 + 30], 0, fill=None)
    d.text((180, h / 2 + 6), texto[0].upper(), font=fonte(220), fill=(255, 255, 255), anchor='mm')
    d.text((180 * 2 + 10, h / 2 - 18), texto.upper(), font=fonte(112), fill=(30, 41, 59), anchor='lm')
    if sufixo:
        d.text((180 * 2 + 14, h / 2 + 84), sufixo, font=fonte(52, False), fill=cor, anchor='lm')
    buf = io.BytesIO()
    img.resize((720, 200), Image.LANCZOS).save(buf, 'PNG', optimize=True)
    return buf.getvalue()


if __name__ == '__main__':
    import sys
    saida = sys.argv[1]
    os.makedirs(saida, exist_ok=True)
    for tipo in DESENHO:
        for v in (0, 1, 2, 3, 5):
            with open(os.path.join(saida, f'{tipo}_{v}.jpg'), 'wb') as f:
                f.write(renderizar(tipo, 'Preto' if tipo not in ('vestido', 'camiseta', 'saia', 'bolsa', 'tenis', 'calca', 'jaqueta') else 'Vinho', v, nome=tipo.title()))
    with open(os.path.join(saida, 'logo.png'), 'wb') as f:
        f.write(logo('cactus tech', '#0d9488', 'eletrônicos & gamer'))
    print('ok')
