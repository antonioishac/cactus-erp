"""White label: aplica a configuração de um lojista (lojas/<slug>.json) e gera o app.

  python tool/loja.py aplicar <slug>                 grava nome, ids, ícones e splash nos projetos
  python tool/loja.py build <slug> android [--sem-assinatura]
  python tool/loja.py build <slug> ios               (somente em Mac)
  python tool/loja.py aplicar padrao                 volta ao estado versionado

O `build` aplica a loja, compila e sempre volta ao padrão. Requer Pillow (pip install pillow).
"""
import json
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

from PIL import Image, ImageDraw

RAIZ = Path(__file__).resolve().parent.parent
RES = RAIZ / "android/app/src/main/res"
ASSETS = RAIZ / "ios/Runner/Assets.xcassets"
PADRAO = "padrao"
DENSIDADES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
XML = '<?xml version="1.0" encoding="utf-8"?>\n'


def erro(msg):
    sys.exit("erro: " + msg)


def carregar(slug):
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]*", slug):
        erro("slug deve ter só letras minúsculas, números e hífen")
    arquivo = RAIZ / "lojas" / f"{slug}.json"
    if not arquivo.exists():
        erro(f"não existe {arquivo}")
    c = json.loads(arquivo.read_text(encoding="utf-8"))
    regras = {
        "nome": r'[^<>"\\$@?/\n][^<>"\\$/\n]{0,29}',
        "applicationId": r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+",
        "bundleId": r"[A-Za-z][A-Za-z0-9-]*(\.[A-Za-z0-9-]+)+",
        "subdominio": r"[a-z0-9][a-z0-9-]*",
        "apiUrl": r"https?://\S+",
        "corPrimaria": r"#[0-9A-Fa-f]{6}",
        "corFundo": r"#[0-9A-Fa-f]{6}",
        "versao": r"\d+\.\d+\.\d+\+\d+",
    }
    for campo, regra in regras.items():
        if not re.fullmatch(regra, str(c.get(campo, ""))):
            erro(f"{arquivo.name}: campo '{campo}' ausente ou inválido")
    if c.get("logo"):
        c["logo"] = arquivo.parent / c["logo"]
        if not c["logo"].exists():
            erro(f"logo não encontrado: {c['logo']}")
    return c


def marca(c, lado):
    """Logo do lojista, ou o ícone padrão (sacola de entrega), em fundo transparente."""
    if c.get("logo"):
        img = Image.open(c["logo"]).convert("RGBA")
        escala = lado / max(img.size)
        img = img.resize((max(1, round(img.width * escala)), max(1, round(img.height * escala))), Image.LANCZOS)
        tela = Image.new("RGBA", (lado, lado))
        tela.alpha_composite(img, ((lado - img.width) // 2, (lado - img.height) // 2))
        return tela
    tela = Image.new("RGBA", (1024, 1024))
    d = ImageDraw.Draw(tela)
    d.arc((332, 90, 692, 530), 180, 360, fill="white", width=64)
    d.line((364, 305, 364, 390), fill="white", width=64)
    d.line((660, 305, 660, 390), fill="white", width=64)
    d.rounded_rectangle((162, 340, 862, 934), 96, fill="white")
    d.line((352, 640, 472, 752, 690, 520), fill=c["corPrimaria"], width=80, joint="curve")
    return tela.resize((lado, lado), Image.LANCZOS)


def icone(c, lado, ocupacao, fundo):
    tela = Image.new("RGBA", (lado, lado), fundo or (0, 0, 0, 0))
    m = marca(c, round(lado * ocupacao))
    pos = (lado - m.width) // 2
    tela.alpha_composite(m, (pos, pos))
    return tela


def salvar(img, caminho):
    caminho.parent.mkdir(parents=True, exist_ok=True)
    img.save(caminho)


def escrever(caminho, texto):
    caminho.parent.mkdir(parents=True, exist_ok=True)
    caminho.write_text(texto, encoding="utf-8", newline="\n")


def fundo_icone(c):
    # logo do lojista sobre o fundo claro; o ícone padrão (branco) sobre a cor primária
    return c["corFundo"] if c.get("logo") else c["corPrimaria"]


def gerar_android(c):
    fundo = fundo_icone(c)
    for nome, escala in DENSIDADES.items():
        pasta = RES / f"mipmap-{nome}"
        salvar(icone(c, round(48 * escala), 0.72, fundo), pasta / "ic_launcher.png")
        salvar(icone(c, round(108 * escala), 0.56, None), pasta / "ic_launcher_foreground.png")
        salvar(icone(c, round(144 * escala), 0.8, None), pasta / "launch_image.png")
    escrever(RES / "values/loja_cores.xml",
             XML + f'<resources>\n    <color name="loja_fundo">{fundo}</color>\n</resources>\n')
    escrever(RES / "mipmap-anydpi-v26/ic_launcher.xml", XML
             + '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
             '    <background android:drawable="@color/loja_fundo"/>\n'
             '    <foreground android:drawable="@mipmap/ic_launcher_foreground"/>\n'
             '</adaptive-icon>\n')
    splash = (XML + '<layer-list xmlns:android="http://schemas.android.com/apk/res/android">\n'
              '    <item android:drawable="@color/loja_fundo" />\n'
              '    <item>\n        <bitmap android:gravity="center" android:src="@mipmap/launch_image" />\n    </item>\n'
              '</layer-list>\n')
    escrever(RES / "drawable/launch_background.xml", splash)
    escrever(RES / "drawable-v21/launch_background.xml", splash)
    # Android 12+ usa o splash do sistema; a variante night precisa existir porque tem precedência sobre v31
    for pasta, base in (("values-v31", "Light"), ("values-night-v31", "Black")):
        escrever(RES / pasta / "styles.xml", XML + '<resources>\n'
                 f'    <style name="LaunchTheme" parent="@android:style/Theme.{base}.NoTitleBar">\n'
                 '        <item name="android:windowBackground">@drawable/launch_background</item>\n'
                 '        <item name="android:windowSplashScreenBackground">@color/loja_fundo</item>\n'
                 '        <item name="android:windowSplashScreenAnimatedIcon">@mipmap/ic_launcher_foreground</item>\n'
                 '    </style>\n</resources>\n')


def gerar_ios(c):
    fundo = fundo_icone(c)
    pasta = ASSETS / "AppIcon.appiconset"
    for item in json.loads((pasta / "Contents.json").read_text(encoding="utf-8"))["images"]:
        lado = round(float(item["size"].split("x")[0]) * int(item["scale"][0]))
        # a Apple recusa ícone com transparência
        salvar(icone(c, lado, 0.72, fundo).convert("RGB"), pasta / item["filename"])
    for sufixo, escala in (("", 1), ("@2x", 2), ("@3x", 3)):
        salvar(icone(c, 168 * escala, 0.8, None), ASSETS / f"LaunchImage.imageset/LaunchImage{sufixo}.png")
    story = RAIZ / "ios/Runner/Base.lproj/LaunchScreen.storyboard"
    r, g, b = (f"{int(fundo[i:i + 2], 16) / 255:.4f}" for i in (1, 3, 5))
    texto = story.read_text(encoding="utf-8")
    texto = re.sub(r'(<color key="backgroundColor" )red="[^"]*" green="[^"]*" blue="[^"]*"',
                   rf'\g<1>red="{r}" green="{g}" blue="{b}"', texto)
    texto = re.sub(r'(<image name="LaunchImage" )width="\d+" height="\d+"', r'\g<1>width="168" height="168"', texto)
    escrever(story, texto)


def aplicar(slug):
    c = carregar(slug)
    gerar_android(c)
    gerar_ios(c)
    props = RAIZ / "android/loja.properties"
    xcconfig = RAIZ / "ios/Flutter/Loja.xcconfig"
    if slug == PADRAO:  # os projetos já trazem estes valores
        props.unlink(missing_ok=True)
        xcconfig.unlink(missing_ok=True)
    else:
        nome = c["nome"].replace("'", "\\\\'")  # aspas simples precisam de escape no XML do Android
        escrever(props, f"nome={nome}\napplicationId={c['applicationId']}\n")
        escrever(xcconfig, f"LOJA_NOME={c['nome']}\nLOJA_BUNDLE_ID={c['bundleId']}\n")


def material_loja(slug, c):
    saida = RAIZ / "build/loja" / slug
    fundo = fundo_icone(c)
    salvar(icone(c, 512, 0.72, fundo), saida / "play-icone-512.png")
    destaque = Image.new("RGBA", (1024, 500), fundo)
    destaque.alpha_composite(marca(c, 340), (342, 80))
    salvar(destaque.convert("RGB"), saida / "play-destaque-1024x500.png")
    salvar(icone(c, 1024, 0.72, fundo).convert("RGB"), saida / "appstore-icone-1024.png")
    return saida


def build(slug, plataforma, sem_assinatura):
    c = carregar(slug)
    if slug == PADRAO:
        erro("crie o arquivo do lojista (copie lojas/exemplo.json)")
    if not c["apiUrl"].startswith("https://"):
        erro("apiUrl de publicação precisa ser https://")
    if "suaempresa" in c["apiUrl"] + c["applicationId"] + c["bundleId"]:
        erro("troque os valores de exemplo (suaempresa)")
    if plataforma == "ios" and sys.platform != "darwin":
        erro("iOS só compila em Mac (ou serviço de build com macOS)")
    env = dict(os.environ)
    if plataforma == "android":
        nomes = (f"key.{slug}.properties", "key.properties")
        chave = next((n for n in nomes if (RAIZ / "android" / n).exists()), None)
        if chave:
            env["ORG_GRADLE_PROJECT_lojaKeyProperties"] = chave
        elif not sem_assinatura:
            erro(f"falta android/key.{slug}.properties (ver publicacao/GUIA-PUBLICACAO.md) ou use --sem-assinatura")
    flutter = shutil.which("flutter") or erro("flutter não está no PATH")
    nome_versao, numero = c["versao"].split("+")
    comando = [flutter, "build", "appbundle" if plataforma == "android" else "ipa", "--release",
               f"--build-name={nome_versao}", f"--build-number={numero}",
               f"--dart-define=API_URL={c['apiUrl']}", f"--dart-define=LOJA_SUBDOMINIO={c['subdominio']}"]
    try:
        aplicar(slug)
        codigo = subprocess.run(comando, cwd=RAIZ, env=env).returncode
    finally:
        aplicar(PADRAO)
    if codigo == 0:
        print(f"imagens para as fichas das lojas: {material_loja(slug, c)}")
    sys.exit(codigo)


if __name__ == "__main__":
    args = [a for a in sys.argv[1:] if a != "--sem-assinatura"]
    if len(args) == 2 and args[0] == "aplicar":
        aplicar(args[1])
    elif len(args) == 3 and args[0] == "build" and args[2] in ("android", "ios"):
        build(args[1], args[2], "--sem-assinatura" in sys.argv)
    else:
        sys.exit(__doc__)
