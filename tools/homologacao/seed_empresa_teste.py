"""Cadastra a empresa de teste e a configuração fiscal em HOMOLOGAÇÃO (tpAmb=2) via API local.

Regras:
- Todo valor vem de variável de ambiente (ver seed.env.exemplo). Nada real fica no código ou no git.
- Só fala com localhost e só grava com tpAmb=2 (ambiente de homologação). Qualquer outro valor é recusado.
- PIN do certificado A3 nunca é pedido nem lido. Só o alias do certificado é informado.
- Sem --executar, o script só valida e lista o que falta (nenhuma chamada HTTP).

Uso:
    set -a; . tools/homologacao/seed.env; set +a      # carrega as variáveis (arquivo local, fora do git)
    python tools/homologacao/seed_empresa_teste.py              # valida e lista pendências
    python tools/homologacao/seed_empresa_teste.py --executar   # grava na API local
"""
import json, os, sys, urllib.request, urllib.error

PORTA_CADASTRO = 8081   # cadastro-base-service
PORTA_SEGURANCA = 8082  # seguranca-service
TP_AMB_HOMOLOGACAO = '2'

# Código IBGE da UF (2 primeiros dígitos do código do município).
CODIGO_IBGE_UF = {'RO': 11, 'AC': 12, 'AM': 13, 'RR': 14, 'PA': 15, 'AP': 16, 'TO': 17, 'MA': 21, 'PI': 22,
                  'CE': 23, 'RN': 24, 'PB': 25, 'PE': 26, 'AL': 27, 'SE': 28, 'BA': 29, 'MG': 31, 'ES': 32,
                  'RJ': 33, 'SP': 35, 'PR': 41, 'SC': 42, 'RS': 43, 'MS': 50, 'MT': 51, 'GO': 52, 'DF': 53}

OBRIGATORIAS = {
    'CACTUS_HML_USUARIO': 'login de um usuário ADMIN do ambiente local',
    'CACTUS_HML_SENHA_ARQUIVO': 'caminho de arquivo com a senha desse usuário (fora do git)',
    'CACTUS_HML_RAZAO_SOCIAL': 'razão social da empresa de teste',
    'CACTUS_HML_CNPJ': 'CNPJ de teste (14 dígitos, com DV válido)',
    'CACTUS_HML_IE': 'inscrição estadual de teste',
    'CACTUS_HML_UF': 'sigla da UF (ex.: SP)',
    'CACTUS_HML_MUNICIPIO': 'nome do município',
    'CACTUS_HML_MUNICIPIO_IBGE': 'código IBGE do município (7 dígitos, iniciando pelo código da UF)',
    'CACTUS_HML_CRT': 'regime tributário: 1 (Simples), 2 (Simples excesso) ou 3 (Normal)',
}
OPCIONAIS = {
    'CACTUS_HML_CSC': 'CSC da NFC-e de homologação (só para NFC-e)',
    'CACTUS_HML_ID_CSC': 'idCSC da NFC-e de homologação, 1 a 6 dígitos (só para NFC-e)',
    'CACTUS_HML_TP_AMB': 'se informado, precisa ser 2 (o script recusa qualquer outro valor)',
    'CACTUS_HML_NOME_FANTASIA': 'nome fantasia de teste',
    'CACTUS_HML_LOGRADOURO': 'logradouro de teste',
    'CACTUS_HML_NUMERO': 'número do endereço de teste',
    'CACTUS_HML_BAIRRO': 'bairro de teste',
    'CACTUS_HML_CEP': 'CEP de teste (8 dígitos)',
    'CACTUS_HML_TIPO_CERT': 'A1 ou A3 (padrão A3)',
    'CACTUS_HML_CERT_ALIAS': 'alias do certificado (nunca o PIN)',
    'CACTUS_HML_EMPRESA_ID': 'id de empresa já cadastrada: se informado, só atualiza a configuração fiscal',
    'CACTUS_HML_SERIE_NFE': 'série da NF-e de homologação (padrão 1)',
    'CACTUS_HML_SERIE_NFCE': 'série da NFC-e de homologação (padrão 1)',
}


def ler_ambiente():
    return {k: (os.environ.get(k) or '').strip() for k in list(OBRIGATORIAS) + list(OPCIONAIS)}


def dv_cnpj_ok(cnpj):
    if len(cnpj) != 14 or not cnpj.isdigit() or cnpj == cnpj[0] * 14:
        return False
    for tamanho in (12, 13):
        pesos = [5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2] if tamanho == 12 else [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2]
        soma = sum(int(d) * p for d, p in zip(cnpj[:tamanho], pesos))
        dv = 0 if soma % 11 < 2 else 11 - soma % 11
        if int(cnpj[tamanho]) != dv:
            return False
    return True


def validar(env):
    """Devolve (pendencias, avisos). Pendência = campo faltando ou inválido; aviso = não bloqueia."""
    pendencias, avisos = [], []
    for chave, descricao in OBRIGATORIAS.items():
        if not env[chave]:
            pendencias.append(f'{chave} — {descricao}')
    if env['CACTUS_HML_TP_AMB'] and env['CACTUS_HML_TP_AMB'] != TP_AMB_HOMOLOGACAO:
        pendencias.append(f'CACTUS_HML_TP_AMB={env["CACTUS_HML_TP_AMB"]!r}: recusado, só tpAmb=2 (homologação)')
    if env['CACTUS_HML_CNPJ'] and not dv_cnpj_ok(env['CACTUS_HML_CNPJ']):
        pendencias.append('CACTUS_HML_CNPJ: 14 dígitos com dígito verificador inválido')
    uf = env['CACTUS_HML_UF'].upper()
    if uf and uf not in CODIGO_IBGE_UF:
        pendencias.append(f'CACTUS_HML_UF={uf!r}: sigla de UF inexistente')
    ibge = env['CACTUS_HML_MUNICIPIO_IBGE']
    if ibge:
        if not (ibge.isdigit() and len(ibge) == 7):
            pendencias.append('CACTUS_HML_MUNICIPIO_IBGE: precisa ter 7 dígitos')
        elif uf in CODIGO_IBGE_UF and int(ibge[:2]) != CODIGO_IBGE_UF[uf]:
            pendencias.append(f'CACTUS_HML_MUNICIPIO_IBGE={ibge}: não pertence à UF {uf}')
    if env['CACTUS_HML_CRT'] and env['CACTUS_HML_CRT'] not in ('1', '2', '3'):
        pendencias.append('CACTUS_HML_CRT: deve ser 1, 2 ou 3')
    id_csc = env['CACTUS_HML_ID_CSC']
    if id_csc and not (id_csc.isdigit() and 1 <= len(id_csc) <= 6):
        pendencias.append('CACTUS_HML_ID_CSC: 1 a 6 dígitos')
    if env['CACTUS_HML_CEP'] and not (env['CACTUS_HML_CEP'].isdigit() and len(env['CACTUS_HML_CEP']) == 8):
        pendencias.append('CACTUS_HML_CEP: 8 dígitos')
    tipo_cert = env['CACTUS_HML_TIPO_CERT'].upper() or 'A3'
    if tipo_cert not in ('A1', 'A3'):
        pendencias.append('CACTUS_HML_TIPO_CERT: deve ser A1 ou A3')
    for chave, descricao in OPCIONAIS.items():
        if not env[chave] and chave not in ('CACTUS_HML_TP_AMB', 'CACTUS_HML_CERT_ALIAS', 'CACTUS_HML_EMPRESA_ID'):
            avisos.append(f'{chave} não informado — {descricao}')
    if not env['CACTUS_HML_CERT_ALIAS']:
        avisos.append('CACTUS_HML_CERT_ALIAS não informado — a configuração fiscal fica sem certificado até o A3 ser ligado')
    return pendencias, avisos


def chamar(porta, metodo, caminho, corpo=None, token=None):
    url = f'http://localhost:{porta}{caminho}'  # só localhost: nunca falar com outro host daqui
    dados = json.dumps(corpo).encode() if corpo is not None else None
    req = urllib.request.Request(url, data=dados, method=metodo)
    req.add_header('Content-Type', 'application/json')
    if token:
        req.add_header('Authorization', 'Bearer ' + token)
    try:
        with urllib.request.urlopen(req, timeout=60) as resp:
            texto = resp.read()
            return json.loads(texto) if texto else None
    except urllib.error.HTTPError as e:
        raise SystemExit(f'{metodo} {url} -> {e.code}: {e.read().decode("utf-8", "replace")[:400]}')


def login(env):
    with open(env['CACTUS_HML_SENHA_ARQUIVO'], encoding='utf-8') as f:
        senha = f.readline().strip()
    r = chamar(PORTA_SEGURANCA, 'POST', '/api/v1/auth/dev-login', {'login': env['CACTUS_HML_USUARIO'], 'senha': senha})
    return r['accessToken']


def corpo_empresa(env):
    return {
        'razaoSocial': env['CACTUS_HML_RAZAO_SOCIAL'],
        'nomeFantasia': env['CACTUS_HML_NOME_FANTASIA'] or None,
        'cnpj': env['CACTUS_HML_CNPJ'],
        'inscricaoEstadual': env['CACTUS_HML_IE'],
        'crt': env['CACTUS_HML_CRT'],
        'tipo': 'MATRIZ',
        'tipoEstabelecimento': 'VAREJO',
        'logradouro': env['CACTUS_HML_LOGRADOURO'] or None,
        'numero': env['CACTUS_HML_NUMERO'] or None,
        'bairro': env['CACTUS_HML_BAIRRO'] or None,
        'cep': env['CACTUS_HML_CEP'] or None,
        'municipio': env['CACTUS_HML_MUNICIPIO'],
        'uf': env['CACTUS_HML_UF'].upper(),
        'codigoIbgeMunicipio': int(env['CACTUS_HML_MUNICIPIO_IBGE']),
        'codigoIbgeUf': CODIGO_IBGE_UF[env['CACTUS_HML_UF'].upper()],
        'situacao': 'ATIVO',
    }


def corpo_fiscal(env):
    return {
        'tipoCertificado': (env['CACTUS_HML_TIPO_CERT'] or 'A3').upper(),
        'certificadoAlias': env['CACTUS_HML_CERT_ALIAS'] or None,
        'ambienteFiscal': 'HOMOLOGACAO',
        'serieNfe': env['CACTUS_HML_SERIE_NFE'] or '1',
        'serieNfce': env['CACTUS_HML_SERIE_NFCE'] or '1',
        'csc': env['CACTUS_HML_CSC'] or None,
        'cscIdToken': env['CACTUS_HML_ID_CSC'] or None,
    }


def executar(env):
    token = login(env)
    empresa_id = env['CACTUS_HML_EMPRESA_ID']
    if not empresa_id:
        criada = chamar(PORTA_CADASTRO, 'POST', '/api/v1/empresas', corpo_empresa(env), token)
        empresa_id = str(criada['id'])
        print(f'empresa criada: id={empresa_id}')
    else:
        print(f'empresa existente: id={empresa_id} (só configuração fiscal)')
    chamar(PORTA_CADASTRO, 'PUT', f'/api/v1/empresas/{empresa_id}/configuracao-fiscal', corpo_fiscal(env), token)
    print('configuração fiscal gravada (ambienteFiscal=HOMOLOGACAO, tpAmb=2)')


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    env = ler_ambiente()
    pendencias, avisos = validar(env)
    if pendencias:
        print('PENDÊNCIAS (nada foi enviado à API):')
        for p in pendencias:
            print('  - ' + p)
        if not all(env[k] for k in OBRIGATORIAS):
            print('Faltam variáveis obrigatórias. Veja tools/homologacao/seed.env.exemplo.')
        return 2
    for a in avisos:
        print('aviso: ' + a)
    if '--executar' not in sys.argv:
        print('Validação OK. Rode com --executar para gravar na API local (homologação).')
        return 0
    executar(env)
    return 0


if __name__ == '__main__':
    sys.exit(main())
