"""Cliente HTTP mínimo para a massa de demonstração. Credenciais só por arquivo/ambiente, nunca no código."""
import json, os, urllib.request, urllib.error, urllib.parse

PORTAS = dict(seg=8082, cad=8081, est=8083, comp=8084, ged=8085, bi=8086, sinc=8087, vend=8088, fisc=8089,
              os=8090, crm=8091, loja=8092, fin=8093, cont=8094)
_token = None


class Erro(Exception):
    def __init__(self, status, corpo, metodo, url):
        super().__init__(f'{metodo} {url} -> {status}: {corpo[:400]}')
        self.status = status


def login(usuario, senha):
    global _token
    _, r = chamar('seg', 'POST', '/api/v1/auth/dev-login', {'login': usuario, 'senha': senha}, auth=False)
    _token = r['accessToken']
    return r


def chamar(srv, metodo, caminho, corpo=None, auth=True, params=None, bruto=None, cabecalhos=None):
    url = f'http://localhost:{PORTAS[srv]}{caminho}'
    if params:
        url += '?' + urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})
    dados = bruto if bruto is not None else (json.dumps(corpo).encode() if corpo is not None else None)
    req = urllib.request.Request(url, data=dados, method=metodo)
    if bruto is None:
        req.add_header('Content-Type', 'application/json')
    for k, v in (cabecalhos or {}).items():
        req.add_header(k, v)
    if auth and _token:
        req.add_header('Authorization', 'Bearer ' + _token)
    try:
        with urllib.request.urlopen(req, timeout=60) as f:
            texto = f.read()
            return f.status, (json.loads(texto) if texto and f.headers.get_content_type() == 'application/json' else texto)
    except urllib.error.HTTPError as e:
        raise Erro(e.code, e.read().decode('utf-8', 'replace'), metodo, url) from None


def get(srv, caminho, **params):
    return chamar(srv, 'GET', caminho, params=params)[1]


def post(srv, caminho, corpo=None, **params):
    return chamar(srv, 'POST', caminho, corpo if corpo is not None else {}, params=params)[1]


def put(srv, caminho, corpo):
    return chamar(srv, 'PUT', caminho, corpo)[1]


def tudo(srv, caminho, **params):
    """Percorre as páginas de um GET paginado (conteudo/ultimaPagina)."""
    pagina, saida = 0, []
    while True:
        r = get(srv, caminho, page=pagina, size=200, **params)
        if isinstance(r, list):
            return r
        saida += r['conteudo']
        if r.get('ultimaPagina', True):
            return saida
        pagina += 1
