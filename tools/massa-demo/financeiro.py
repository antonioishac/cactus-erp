"""Financeiro: despesas fixas, baixas parciais/totais de receber e pagar, movimentos de caixa/banco, transferência e aplicação."""
import datetime
import random

import api

EMPRESA = 1
HOJE = datetime.date.today()
R = random.Random(8080)
DESPESAS = [('DEMO-ALU', 'Aluguel da loja', 6800), ('DEMO-ENE', 'Energia elétrica', 1900), ('DEMO-AGU', 'Água e esgoto', 420), ('DEMO-NET', 'Internet e telefonia', 380),
            ('DEMO-FOL', 'Folha de pagamento', 14500), ('DEMO-IMP', 'Impostos (DAS)', 5200), ('DEMO-MKT', 'Marketing e panfletagem', 750), ('DEMO-MAN', 'Manutenção de equipamentos', 640)]


def naturezas():
    ex = {n['codigo']: n for n in api.tudo('fin', '/api/v1/naturezas-financeiras', empresaId=EMPRESA)}
    for cod, desc, _ in DESPESAS:
        if cod not in ex:
            ex[cod] = api.post('fin', '/api/v1/naturezas-financeiras', {'empresaId': EMPRESA, 'codigo': cod, 'descricao': desc, 'tipo': 'DESPESA'})
    return ex


def despesas_fixas(nat, fornecedores):
    feitas = 0
    existentes = {c['numeroDocumento'] for c in api.tudo('fin', '/api/v1/contas-pagar', empresaId=EMPRESA) if c.get('numeroDocumento')}
    for mes_atras in (2, 1, 0):
        base = (HOJE.replace(day=1) - datetime.timedelta(days=30 * mes_atras)).replace(day=1)
        for i, (cod, desc, valor) in enumerate(DESPESAS):
            doc = f'{cod}-{base:%Y%m}'
            if doc in existentes:
                continue
            venc = base + datetime.timedelta(days=4 + 3 * i)
            api.post('fin', '/api/v1/contas-pagar', {'empresaId': EMPRESA, 'fornecedorId': fornecedores[i % len(fornecedores)], 'naturezaFinanceiraId': nat[cod]['id'],
                                                     'tipoDocumentoId': 1, 'numeroDocumento': doc, 'descricao': f'{desc} {base:%m/%Y}', 'dataEmissao': base.isoformat(),
                                                     'dataVencimento': venc.isoformat(), 'percentualMultaAtraso': 2, 'percentualJurosDiaAtraso': 0.033,
                                                     'valorOriginal': round(valor * R.uniform(0.92, 1.1), 2)})
            feitas += 1
    return feitas


def baixar(tipo, conta_bancaria, fracao_pagas=0.7):
    """tipo = 'receber' | 'pagar'. Baixa total em `fracao_pagas` dos títulos em aberto; parte dos demais recebe baixa parcial; o resto fica em aberto/vencido."""
    caminho = f'/api/v1/contas-{tipo}'
    resumo = {'total': 0, 'parcial': 0, 'abertos': 0}
    for c in api.tudo('fin', caminho, empresaId=EMPRESA):
        if c['situacao'] not in ('ABERTA', 'PARCIAL') or c['valorSaldo'] <= 0:
            continue
        sorte = R.random()
        if sorte < fracao_pagas:
            api.post('fin', f'{caminho}/{c["id"]}/baixas', {'valorBaixa': c['valorSaldo'], 'contaBancariaId': conta_bancaria, 'formaPagamentoId': R.choice([1, 2]),
                                                              'dataBaixa': HOJE.isoformat(), 'observacao': 'Baixa demo'})
            resumo['total'] += 1
        elif sorte < fracao_pagas + 0.1:
            api.post('fin', f'{caminho}/{c["id"]}/baixas', {'valorBaixa': round(c['valorSaldo'] / 2, 2), 'contaBancariaId': conta_bancaria, 'formaPagamentoId': 1,
                                                              'dataBaixa': HOJE.isoformat(), 'observacao': 'Baixa parcial demo'})
            resumo['parcial'] += 1
        else:
            resumo['abertos'] += 1
    return resumo


def tesouraria(banco, caixa):
    """Sangria do caixa para o banco, aplicação e um resgate — usa os fluxos reais de tesouraria."""
    api.post('fin', '/api/v1/movimentos-caixa-banco', {'contaBancariaId': caixa, 'tipoMovimento': 'ENTRADA', 'valor': 5000, 'dataMovimento': HOJE.isoformat(), 'historico': 'Fundo de troco (demo)'})
    api.post('fin', '/api/v1/movimentos-caixa-banco', {'contaBancariaId': banco, 'tipoMovimento': 'ENTRADA', 'valor': 60000, 'dataMovimento': HOJE.isoformat(), 'historico': 'Aporte de capital de giro (demo)'})
    return 'ok'
