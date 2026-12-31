"""Cenários HML-NFE-01..09 e HML-DFE contra o ERP local, SOMENTE EM HOMOLOGAÇÃO (tpAmb=2).

Matriz e regras: docs/claude/homologacao-certificado-a3.md (seção 4). O script só fala com localhost (e com o
container MySQL local no cenário de duplicidade), nunca abre o certificado nem pede senha/PIN: quem faz isso é o
fiscal-service, subido pelo dono com subir-fiscal-a1.ps1.

Uso (na raiz do repositório; lê tools/homologacao/seed.env):
    python tools/homologacao/testar_nfe_homologacao.py preparar     # cria dados fictícios locais, nada vai à SEFAZ
    python tools/homologacao/testar_nfe_homologacao.py verificar    # confere configuração, nada vai à SEFAZ
    python tools/homologacao/testar_nfe_homologacao.py executar --transmitir
    opções de executar: --salvar-danfe (PDF com dados reais, fora do repositório), --sem-dfe

Cada envio é marcado em estado.json ANTES de sair e não é repetido em nova execução. Estado e evidências
mascaradas ficam em %USERPROFILE%\\.cactus\\homologacao (fora do repositório).
"""
import datetime as dt
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

AQUI = os.path.dirname(os.path.abspath(__file__))
PASTA = os.path.join(os.path.expanduser('~'), '.cactus', 'homologacao')
PORTAS = {'seg': 8082, 'cad': 8081, 'est': 8083, 'vend': 8088, 'fisc': 8089}
PAUSA_SEFAZ = 5  # segundos entre chamadas que chegam à SEFAZ
JUSTIFICATIVA = 'Teste de homologacao do ERP sem valor fiscal'
CPF_FICTICIO = '31415926590'
CPF_FICTICIO_IE = '27182818205'
IE_INVALIDA = '111111111111'


class Parar(Exception):
    """Interrompe a execução inteira (certificado, consumo indevido, comunicação, ambiente)."""


class ErroApi(Exception):
    def __init__(self, status, corpo, metodo, caminho):
        try:
            dados = json.loads(corpo)
        except ValueError:
            dados = {}
        self.status = status
        self.codigo = dados.get('codigo') or ''
        super().__init__(f'{metodo} {caminho} -> {status} {self.codigo}: {dados.get("detail") or corpo[:300]}')


# ---------------------------------------------------------------- ambiente, máscara, estado

def ler_env():
    env = {}
    arquivo = os.path.join(AQUI, 'seed.env')
    if os.path.exists(arquivo):
        with open(arquivo, encoding='utf-8') as f:
            for linha in f:
                linha = linha.strip()
                if linha and not linha.startswith('#') and '=' in linha:
                    chave, valor = linha.split('=', 1)
                    env[chave] = valor.strip().strip('"\'')
    env.update({k: v for k, v in os.environ.items() if k.startswith('CACTUS_HML_') and v})
    if env.get('CACTUS_HML_TP_AMB', '2') != '2':
        raise Parar('CACTUS_HML_TP_AMB diferente de 2: recusado, só homologação')
    if not env.get('CACTUS_HML_EMPRESA_ID', '').isdigit():
        raise Parar('CACTUS_HML_EMPRESA_ID ausente: rode seed_empresa_teste.py antes')
    return env


ENV = {}
SENSIVEIS = ('RAZAO_SOCIAL', 'NOME_FANTASIA', 'CNPJ', 'IE', 'LOGRADOURO', 'BAIRRO', 'CEP', 'CSC')


def mascarar_numero(valor):
    return valor[:6] + '...' + valor[-4:] if valor and len(valor) > 10 else (('...' + valor[-4:]) if valor else valor)


def limpar(texto):
    if texto is None:
        return None
    texto = str(texto)
    for chave in SENSIVEIS:
        valor = ENV.get('CACTUS_HML_' + chave, '')
        if len(valor) >= 4:
            texto = re.sub(re.escape(valor), f'<{chave}>', texto, flags=re.IGNORECASE)
    texto = re.sub(r'(?i)\b(CN|OU|O)=[^,;\]]+', r'\1=<oculto>', texto)
    texto = re.sub(r'(?i)(file:)?[a-z]:[\\/][^,;\]"]*', '<caminho>', texto)
    texto = re.sub(r'\d{2}\.?\d{3}\.?\d{3}/\d{4}-?\d{2}', '<documento>', texto)
    return re.sub(r'\d{8,}', lambda m: mascarar_numero(m.group()), texto)


def estado_arquivo():
    return os.path.join(PASTA, 'estado.json')


def ler_estado():
    try:
        with open(estado_arquivo(), encoding='utf-8') as f:
            return json.load(f)
    except FileNotFoundError:
        return {}


def gravar_estado(estado):
    os.makedirs(PASTA, exist_ok=True)
    with open(estado_arquivo(), 'w', encoding='utf-8') as f:
        json.dump(estado, f, indent=1)


def evidencia(cenario, resultado, **campos):
    linha = {'cenario': cenario, 'data': dt.datetime.now().isoformat(timespec='seconds'), 'resultado': resultado}
    linha.update({k: limpar(v) for k, v in campos.items() if v is not None})
    os.makedirs(PASTA, exist_ok=True)
    with open(os.path.join(PASTA, f'evidencias-{dt.date.today():%Y%m%d}.jsonl'), 'a', encoding='utf-8') as f:
        f.write(json.dumps(linha, ensure_ascii=False) + '\n')
    detalhes = ' '.join(f'{k}={v}' for k, v in linha.items() if k not in ('cenario', 'data', 'resultado'))
    print(f'{cenario}: {resultado} {detalhes}')


# ---------------------------------------------------------------- HTTP (só localhost)

TOKEN = None


def chamar(servico, metodo, caminho, corpo=None, binario=False, **params):
    url = f'http://localhost:{PORTAS[servico]}{caminho}'
    if params:
        url += '?' + urllib.parse.urlencode(params)
    req = urllib.request.Request(url, method=metodo,
                                 data=json.dumps(corpo).encode() if corpo is not None else None)
    req.add_header('Content-Type', 'application/json')
    if TOKEN:
        req.add_header('Authorization', 'Bearer ' + TOKEN)
    try:
        with urllib.request.urlopen(req, timeout=180) as resposta:
            dados = resposta.read()
            if binario:
                return dados
            return json.loads(dados) if dados else None
    except urllib.error.HTTPError as e:
        erro = ErroApi(e.code, e.read().decode('utf-8', 'replace'), metodo, caminho)
        if 'CERTIFICADO' in erro.codigo:
            raise Parar(f'falha de certificado, nada mais será enviado: {erro}') from None
        raise erro from None
    except OSError as e:
        raise Parar(f'sem resposta de localhost:{PORTAS[servico]} ({metodo} {caminho}): {e}') from None


def get(servico, caminho, **params):
    return chamar(servico, 'GET', caminho, **params)


def post(servico, caminho, corpo=None):
    return chamar(servico, 'POST', caminho, corpo if corpo is not None else {})


def lista(servico, caminho, **params):
    pagina, saida = 0, []
    while True:
        r = get(servico, caminho, page=pagina, size=200, **params)
        if isinstance(r, list):
            return r
        saida += r['conteudo']
        if r.get('ultimaPagina', True):
            return saida
        pagina += 1


def achar(itens, condicao):
    return next((i for i in itens if condicao(i)), None)


def login():
    global TOKEN
    with open(ENV['CACTUS_HML_SENHA_ARQUIVO'], encoding='utf-8') as f:
        senha = f.readline().strip()
    TOKEN = post('seg', '/api/v1/auth/dev-login', {'login': ENV['CACTUS_HML_USUARIO'], 'senha': senha})['accessToken']


def empresa_id():
    return int(ENV['CACTUS_HML_EMPRESA_ID'])


# ---------------------------------------------------------------- preparar (local, sem SEFAZ)

def obter_ou_criar(servico, caminho, condicao, corpo):
    return achar(lista(servico, caminho), condicao) or post(servico, caminho, corpo)


def endereco():
    return {'logradouro': ENV.get('CACTUS_HML_LOGRADOURO') or 'Rua de Teste', 'numero': '1',
            'bairro': ENV.get('CACTUS_HML_BAIRRO') or 'Centro', 'cep': ENV.get('CACTUS_HML_CEP') or None,
            'municipio': ENV['CACTUS_HML_MUNICIPIO'], 'uf': ENV['CACTUS_HML_UF'].upper(),
            'codigoIbgeMunicipio': int(ENV['CACTUS_HML_MUNICIPIO_IBGE']),
            'codigoIbgeUf': int(ENV['CACTUS_HML_MUNICIPIO_IBGE'][:2]), 'principal': True, 'entrega': True,
            'cobranca': True, 'correspondencia': True}


def cliente(nome, cpf, ie=None):
    existente = achar(lista('cad', '/api/v1/clientes'), lambda c: c.get('nome') == nome)
    corpo = {'nome': nome, 'tipoPessoa': 'FISICA', 'cpf': cpf, 'inscricaoEstadual': ie,
             'enderecos': [endereco()], 'situacao': 'ATIVO'}
    registro = existente or post('cad', '/api/v1/clientes', corpo)
    if not ie:
        return registro
    registro = get('cad', f'/api/v1/clientes/{registro["id"]}')
    if registro.get('inscricaoEstadual') != ie:
        corpo['cpf'] = registro.get('documento') or cpf
        registro = chamar('cad', 'PUT', f'/api/v1/clientes/{registro["id"]}', corpo)
    if registro.get('inscricaoEstadual') != ie:
        # Sem a IE gravada a nota sai como não contribuinte e é AUTORIZADA: o HML-NFE-02 não testa nada.
        raise Parar('o cadastro-base não gravou a IE do cliente de teste: reinicie o cadastro-base-service')
    return registro


def preparar():
    emp = empresa_id()
    config = get('cad', f'/api/v1/empresas/{emp}/configuracao-fiscal')
    if config['ambienteFiscal'] != 'HOMOLOGACAO':
        raise Parar('empresa de teste fora de HOMOLOGACAO')
    if not config.get('proximoNumeroNfe'):
        corpo = {k: v for k, v in config.items() if k not in ('id', 'empresaId')}
        # Número alto para não colidir com notas de homologação que outro emissor já tenha enviado nesta série.
        corpo['proximoNumeroNfe'] = int(ENV.get('CACTUS_HML_NUMERO_INICIAL_NFE') or 9001)
        chamar('cad', 'PUT', f'/api/v1/empresas/{emp}/configuracao-fiscal', corpo)

    grupo = obter_ou_criar('cad', '/api/v1/tributacao/grupos-tributarios', lambda g: g['nome'] == 'HML Simples 102',
                           {'nome': 'HML Simples 102', 'origemMercadoria': '0', 'situacao': 'ATIVO'})
    operacao = achar(lista('cad', '/api/v1/tributacao/operacoes-fiscais'), lambda o: o['nome'] == 'HML Venda 5102')
    if not operacao:
        cfop = achar(lista('cad', '/api/v1/cfop'), lambda c: str(c['codigo']) == '5102')
        if not cfop:
            raise Parar('CFOP 5102 não cadastrado')
        operacao = post('cad', '/api/v1/tributacao/operacoes-fiscais',
                        {'nome': 'HML Venda 5102', 'cfopId': cfop['id'], 'situacao': 'ATIVO'})
    configs = lista('cad', '/api/v1/tributacao/configuracoes')
    if not achar(configs, lambda c: c['grupoTributarioId'] == grupo['id'] and c['operacaoFiscalId'] == operacao['id']):
        post('cad', '/api/v1/tributacao/configuracoes', {
            'grupoTributarioId': grupo['id'], 'operacaoFiscalId': operacao['id'],
            'icmsPorUf': [{'ufDestino': ENV['CACTUS_HML_UF'].upper(), 'csosn': 'CSOSN_102'}],
            'pis': {'cst': 'CST_49'}, 'cofins': {'cst': 'CST_49'}})

    produto = achar(lista('cad', '/api/v1/produtos'), lambda p: p['codigoInterno'] == 'HML-NFE-PROD')
    if not produto:
        ncm = achar(lista('cad', '/api/v1/ncm'), lambda n: n['codigo'] == '61091000')
        unidade = achar(lista('cad', '/api/v1/produtos-unidade'), lambda u: u['sigla'] in ('UN', 'CX', 'KG'))
        subgrupo = lista('cad', '/api/v1/produtos-subgrupo')[0]
        produto = post('cad', '/api/v1/produtos', {
            'codigoInterno': 'HML-NFE-PROD', 'nome': 'Produto de teste homologacao', 'ncmId': ncm['id'],
            'produtoUnidadeId': unidade['id'], 'produtoSubgrupoId': subgrupo['id'],
            'grupoTributarioId': grupo['id'], 'valorCusto': 5, 'valorVenda': 10, 'situacao': 'ATIVO'})
    produto = post('cad', f'/api/v1/produtos/{produto["id"]}/recalcular-tributacao-padrao',
                   {'operacaoFiscalId': operacao['id'], 'ufDestino': ENV['CACTUS_HML_UF'].upper()})

    deposito = obter_ou_criar('est', '/api/v1/depositos',
                              lambda d: d['codigo'] == 'HML' and d['empresaId'] == emp,
                              {'empresaId': emp, 'codigo': 'HML', 'nome': 'Deposito homologacao',
                               'tipo': 'PRINCIPAL', 'situacao': 'ATIVO'})
    saldo = achar(lista('est', '/api/v1/saldos', depositoId=deposito['id']), lambda s: s['produtoId'] == produto['id'])
    if not saldo:
        post('est', '/api/v1/movimentos', {
            'produtoId': produto['id'], 'depositoId': deposito['id'], 'tipoMovimento': 'ENTRADA', 'quantidade': 100,
            'custoUnitario': 5, 'origemTipo': 'AJUSTE_MANUAL', 'observacao': 'Saldo para teste de homologacao',
            'chaveIdempotencia': f'hml-saldo-{emp}'})

    normal = cliente('Cliente HML NF-e', CPF_FICTICIO)
    ie_ruim = cliente('Cliente HML IE invalida', CPF_FICTICIO_IE, IE_INVALIDA)

    condicao = achar(lista('vend', '/api/v1/condicoes-pagamento'), lambda c: c.get('vistaPrazo') == 'VISTA')
    forma = achar(lista('cad', '/api/v1/formas-pagamento'), lambda f: f.get('codigoPagamentoNfce') == '01')
    vendedor = lista('vend', '/api/v1/vendedores')[0]
    tipo_nf = lista('vend', '/api/v1/notas-fiscais-tipos')[0]
    estado = ler_estado()
    estado['dados'] = {'produto': produto['id'], 'deposito': deposito['id'], 'cliente': normal['id'],
                       'clienteIe': ie_ruim['id'], 'condicao': condicao['id'], 'forma': forma['id'],
                       'vendedor': vendedor['id'], 'tipoNf': tipo_nf['id']}
    gravar_estado(estado)
    print('dados de teste prontos (nada enviado à SEFAZ)')


# ---------------------------------------------------------------- verificar (local, sem SEFAZ)

def verificar(exigir_certificado=False):
    emp = empresa_id()
    empresa = get('cad', f'/api/v1/empresas/{emp}')
    config = get('cad', f'/api/v1/empresas/{emp}/configuracao-fiscal')
    estado = ler_estado()
    produto = get('cad', f'/api/v1/produtos/{estado["dados"]["produto"]}') if 'dados' in estado else {}
    certificado = get('fisc', '/api/v1/contador/certificado', empresaId=emp)
    itens = [
        ('ambiente fiscal = HOMOLOGACAO (tpAmb=2)', config['ambienteFiscal'] == 'HOMOLOGACAO'),
        ('alias homolog, tipo A1', config.get('certificadoAlias') == 'homolog' and config.get('tipoCertificado') == 'A1'),
        ('série e próximo número de NF-e', bool(config.get('serieNfe') and config.get('proximoNumeroNfe'))),
        ('CRT preenchido', empresa.get('crt') in ('1', '2', '3')),
        ('endereço com código IBGE', all(empresa.get(k) for k in
                                         ('logradouro', 'numero', 'bairro', 'cep', 'municipio', 'uf',
                                          'codigoIbgeMunicipio'))),
        ('inscrição estadual', bool(empresa.get('inscricaoEstadual'))),
        ('dados de teste preparados', bool(produto)),
        ('produto com NCM e CSOSN 102', bool(produto.get('ncmId')) and str(produto.get('csosnPadrao', '')).endswith('102')),
    ]
    certificado_ok = certificado.get('situacao') in ('VALIDO', 'VENCE_EM_BREVE')
    itens.append((f'certificado carregado no fiscal-service ({certificado.get("situacao")})', certificado_ok))
    for nome, ok in itens:
        print(('ok      ' if ok else 'PENDENTE') + ' ' + nome)
    if empresa.get('crt') == '3':
        print('aviso: CRT 3 exige cClassTrib de IBS/CBS no produto; o "preparar" monta só o caso Simples Nacional')
    obrigatorios = itens if exigir_certificado else itens[:-1]
    return all(ok for _, ok in obrigatorios)


# ---------------------------------------------------------------- executar (transmite)

def uma_vez(chave, acao):
    """Marca antes de enviar: um envio já tentado (mesmo rejeitado ou sem resposta) nunca se repete sozinho."""
    estado = ler_estado()
    if chave in estado.setdefault('envios', []):
        print(f'{chave}: já enviado antes, pulado (remova de {estado_arquivo()} só depois de corrigir a causa)')
        return False
    estado['envios'].append(chave)
    gravar_estado(estado)
    time.sleep(PAUSA_SEFAZ)
    try:
        acao()
    except ErroApi as e:
        evidencia(chave, 'ERRO', mensagem=str(e))
        conferir_consumo(str(e))
    return True


def conferir_consumo(texto):
    if re.search(r'\b656\b', texto or '') or 'consumo indevido' in (texto or '').lower():
        raise Parar('SEFAZ apontou consumo indevido (656): aguarde pelo menos 1 hora antes de qualquer envio')


def conferir_retorno(cenario, nota, esperado):
    ok = nota['situacao'] == esperado
    evidencia(cenario, 'OK' if ok else 'FALHOU', situacao=nota['situacao'], cStat=nota.get('codigoStatusSefaz'),
              xMotivo=nota.get('mensagemSefaz'), chave=mascarar_numero(nota.get('chaveAcesso')),
              protocolo=mascarar_numero(nota.get('protocoloAutorizacao')), numero=str(nota.get('numero')))
    conferir_consumo(f'{nota.get("codigoStatusSefaz")} {nota.get("mensagemSefaz")}')
    if nota['situacao'] == 'ERRO':
        raise Parar('falha de comunicação com a SEFAZ (nota em ERRO): não insista, confira a rede e a cadeia TLS')
    return ok


def gerar_nota(nome, cliente_chave):
    """Venda confirmada + NF-e em RASCUNHO; reaproveitada em nova execução."""
    estado = ler_estado()
    if nome in estado.setdefault('notas', {}):
        return get('fisc', f'/api/v1/notas-fiscais/{estado["notas"][nome]}')
    d, emp = estado['dados'], empresa_id()
    venda = post('vend', '/api/v1/vendas', {
        'empresaId': emp, 'condicoesPagamentoId': d['condicao'], 'notaFiscalTipoId': d['tipoNf'],
        'vendedorId': d['vendedor'], 'clienteId': d[cliente_chave], 'formaPagamentoId': d['forma'],
        'dataVenda': dt.date.today().isoformat(), 'observacao': 'Teste de homologacao'})
    post('vend', f'/api/v1/vendas/{venda["id"]}/itens',
         {'produtoId': d['produto'], 'depositoId': d['deposito'], 'quantidade': 1, 'valorUnitario': 10})
    post('vend', f'/api/v1/vendas/{venda["id"]}/confirmar')
    nota = post('fisc', f'/api/v1/notas-fiscais/de-venda/{venda["id"]}')
    estado = ler_estado()
    estado.setdefault('notas', {})[nome] = nota['id']
    gravar_estado(estado)
    return nota


def exigir_homologacao(nota):
    if nota['ambiente'] != 'HOMOLOGACAO':
        raise Parar(f'NF-e #{nota["id"]} não está em HOMOLOGACAO: nada enviado')


def emitir(cenario, nota_id, esperado):
    exigir_homologacao(get('fisc', f'/api/v1/notas-fiscais/{nota_id}'))
    return uma_vez(cenario, lambda: conferir_retorno(
        cenario, post('fisc', f'/api/v1/notas-fiscais/{nota_id}/emitir'), esperado))


def mysql(sql):
    """Só o container local; a senha do MySQL fica dentro do container."""
    r = subprocess.run(['docker', 'exec', '-i', 'cactus-mysql', 'sh', '-c',
                        'mysql -N -uroot -p"$MYSQL_ROOT_PASSWORD" cactus_fiscal'],
                       input=sql, capture_output=True, text=True)
    if r.returncode:
        raise Parar('MySQL local recusou o comando: ' + limpar(r.stderr[-200:]))


def duplicidade(nota_id):
    try:
        post('fisc', f'/api/v1/notas-fiscais/{nota_id}/emitir')
        raise Parar('o ERP aceitou reemitir uma nota AUTORIZADA')
    except ErroApi as e:
        evidencia('HML-NFE-03a', 'OK' if e.status == 409 else 'FALHOU', mensagem=str(e))

    def reenviar():
        # Simula a resposta perdida: a nota volta a ERRO e sai idêntica; a SEFAZ responde 204 e o ERP consulta a chave.
        original = get('fisc', f'/api/v1/notas-fiscais/{nota_id}')
        exigir_homologacao(original)
        mysql(f"update nota_fiscal_eletronica set situacao='ERRO' where id={int(nota_id)} "
              "and ambiente='HOMOLOGACAO' and situacao='AUTORIZADA';")
        nota = post('fisc', f'/api/v1/notas-fiscais/{nota_id}/emitir')
        if not conferir_retorno('HML-NFE-03', nota, 'AUTORIZADA') or nota['chaveAcesso'] != original['chaveAcesso']:
            raise Parar('duplicidade não reconciliada: confira a nota antes de qualquer outro envio')

    uma_vez('HML-NFE-03', reenviar)


def carta(nota_id, sequencia):
    def enviar():
        r = post('fisc', f'/api/v1/notas-fiscais/{nota_id}/cartas-correcao',
                 {'texto': f'Teste de homologacao, carta de correcao numero {sequencia}'})
        ok = r['situacao'] == 'HOMOLOGADA' and r['sequencia'] == sequencia
        evidencia(f'HML-NFE-07.{sequencia}', 'OK' if ok else 'FALHOU', cStat=r.get('codigoStatusSefaz'),
                  xMotivo=r.get('mensagemSefaz'), nSeqEvento=str(r['sequencia']),
                  protocolo=mascarar_numero(r.get('protocolo')))
        conferir_consumo(r.get('mensagemSefaz'))

    uma_vez(f'HML-NFE-07.{sequencia}', enviar)


def cancelar(nota_id):
    uma_vez('HML-NFE-04', lambda: conferir_retorno(
        'HML-NFE-04', post('fisc', f'/api/v1/notas-fiscais/{nota_id}/cancelar', {'justificativa': JUSTIFICATIVA}),
        'CANCELADA'))


def inutilizar():
    def enviar():
        numero = post('cad', f'/api/v1/empresas/{empresa_id()}/configuracao-fiscal/reservar-numero-nfe')
        n = numero['proximoNumeroNfe']
        r = post('fisc', '/api/v1/inutilizacoes-nfe', {
            'empresaId': empresa_id(), 'serie': numero['serieNfe'], 'numeroInicial': n, 'numeroFinal': n,
            'justificativa': JUSTIFICATIVA})
        # SP, BA e AC dispensam o pedido desde 01/11/2026 (AJ.SINIEF 40/2026): DISPENSADA sem chamar a SEFAZ.
        ok = r['situacao'] in ('HOMOLOGADA', 'DISPENSADA')
        evidencia('HML-NFE-06', 'OK' if ok else 'FALHOU', situacao=r['situacao'], cStat=r.get('codigoStatusSefaz'),
                  xMotivo=r.get('mensagemSefaz'), faixa=str(n))
        conferir_consumo(r.get('mensagemSefaz'))

    uma_vez('HML-NFE-06', enviar)


def danfe(nota_id, salvar):
    pdf = chamar('fisc', 'GET', f'/api/v1/notas-fiscais/{nota_id}/danfe', binario=True)
    ok = pdf.startswith(b'%PDF')
    if ok and salvar:
        pasta = os.path.join(PASTA, 'privado')
        os.makedirs(pasta, exist_ok=True)
        with open(os.path.join(pasta, f'danfe-{nota_id}.pdf'), 'wb') as f:
            f.write(pdf)
    evidencia('HML-DANFE', 'OK' if ok else 'FALHOU', bytes=str(len(pdf)),
              conferencia='PDF em privado/ (conferir a olho)' if salvar else 'sem --salvar-danfe')


def dfe():
    emp = empresa_id()
    controle = get('fisc', '/api/v1/dfe/controle', empresaId=emp) or {}
    depois = controle.get('proximaConsultaApos')
    if depois and dt.datetime.fromisoformat(depois.replace('Z', '+00:00')[:19] + '+00:00') > dt.datetime.now(dt.timezone.utc):
        evidencia('HML-DFE-01', 'PULADO', motivo=f'próxima consulta só após {depois}')
        return
    time.sleep(PAUSA_SEFAZ)
    try:
        r = post('fisc', '/api/v1/dfe/consultas', {'empresaId': emp})
    except ErroApi as e:
        evidencia('HML-DFE-01', 'ERRO', mensagem=str(e))
        conferir_consumo(str(e))
        return
    evidencia('HML-DFE-01', 'OK' if r['codigoStatus'] in ('137', '138') else 'FALHOU', cStat=r['codigoStatus'],
              xMotivo=r.get('motivo'), documentos=str(r.get('documentosRecebidos')), ultimoNsu=str(r.get('ultimoNsu')))
    conferir_consumo(f'{r["codigoStatus"]} {r.get("motivo")}')
    evidencia('HML-DFE-02', 'PULADO', motivo='manifestação exige NF-e de terceiro destinada à empresa; fazer na tela /fiscal/dfe')


def executar(argumentos):
    if '--transmitir' not in argumentos:
        raise Parar('executar envia documentos à SEFAZ de homologação: repita com --transmitir')
    if not verificar(exigir_certificado=True):
        raise Parar('há pendências acima: nada foi enviado')
    evidencia('HML-NFE-00', 'PULADO', motivo='status do serviço não é exposto pela API do fiscal-service')

    nota = gerar_nota('principal', 'cliente')
    emitir('HML-NFE-01', nota['id'], 'AUTORIZADA')
    nota = get('fisc', f'/api/v1/notas-fiscais/{nota["id"]}')
    if nota['situacao'] != 'AUTORIZADA':
        raise Parar(f'NF-e principal {nota["situacao"]}: corrija a rejeição antes de seguir '
                    f'({limpar(nota.get("mensagemSefaz"))})')
    danfe(nota['id'], '--salvar-danfe' in argumentos)
    duplicidade(nota['id'])
    carta(nota['id'], 1)
    carta(nota['id'], 2)
    cancelar(nota['id'])

    recusada = gerar_nota('ie', 'clienteIe')
    emitir('HML-NFE-02', recusada['id'], 'REJEITADA')
    inutilizar()
    evidencia('HML-NFE-05', 'PULADO', motivo='exige nota autorizada há mais de 24 h; cancelar manualmente e esperar 501/155')
    evidencia('HML-NFE-08', 'PULADO', motivo='indisponibilidade da SEFAZ não é simulada (exigiria reiniciar o serviço)')
    evidencia('HML-NFE-09', 'PULADO', motivo='falhas de certificado/PIN são cobertas por testes automatizados')
    if '--sem-dfe' not in argumentos:
        dfe()


def main():
    sys.stdout.reconfigure(encoding='utf-8')
    argumentos = sys.argv[1:]
    comando = argumentos[0] if argumentos else 'verificar'
    if comando not in ('preparar', 'verificar', 'executar'):
        print(__doc__)
        return 2
    try:
        ENV.update(ler_env())
        login()
        if comando == 'preparar':
            preparar()
        elif comando == 'verificar':
            return 0 if verificar() else 1
        else:
            executar(argumentos)
    except Parar as e:
        print('PARADO: ' + limpar(str(e)))
        return 1
    except ErroApi as e:
        print('ERRO: ' + limpar(str(e)))
        return 1
    print(f'evidências e estado em {PASTA}')
    return 0


if __name__ == '__main__':
    sys.exit(main())
