"""Vendas B2B pelo ERP: orçamentos em todos os estados, vendas avulsas confirmadas/canceladas (baixa de estoque + títulos a receber)."""
import datetime
import random

import api
from cadastros import indice

EMPRESA = 1
HOJE = datetime.date.today().isoformat()
R = random.Random(31337)


def preparar():
    formas = indice('cad', '/api/v1/formas-pagamento', 'codigo')
    for cod, desc, tef in [('03', 'CARTAO CREDITO', True), ('04', 'CARTAO DEBITO', True), ('05', 'BOLETO', False), ('06', 'VALE ALIMENTACAO', True)]:
        if cod not in formas:
            formas[cod] = api.post('cad', '/api/v1/formas-pagamento', {'codigo': cod, 'descricao': desc, 'tef': tef, 'imprimeVinculado': tef, 'permiteTroco': False,
                                                                      'geraParcelas': cod in ('03', '05'), 'codigoPagamentoNfce': cod if cod != '05' else '15', 'situacao': 'ATIVO'})
    if formas.get('17') and formas['17']['descricao'] != 'PIX':
        f = formas['17']
        formas['17'] = api.put('cad', f'/api/v1/formas-pagamento/{f["id"]}', {'codigo': '17', 'descricao': 'PIX', 'tef': True, 'imprimeVinculado': False, 'permiteTroco': False,
                                                                              'geraParcelas': False, 'codigoPagamentoNfce': '17', 'situacao': 'ATIVO'})
    conds = {c['nome']: c for c in api.tudo('vend', '/api/v1/condicoes-pagamento')}
    for nome, tipo, dias in [('À vista', 'VISTA', [0]), ('30 dias', 'PRAZO', [30]), ('30/60 dias', 'PRAZO', [30, 60]), ('Cartão 3x', 'PRAZO', [30, 60, 90])]:
        if nome not in conds:
            conds[nome] = api.post('vend', '/api/v1/condicoes-pagamento', {'nome': nome, 'vistaPrazo': tipo, 'prazoMedio': sum(dias) // len(dias), 'situacao': 'ATIVO',
                                                                           'parcelas': [{'parcela': i + 1, 'dias': d, 'taxa': 0} for i, d in enumerate(dias)]})
    return {'formas': formas, 'conds': conds}


def _itens(produtos_com_saldo, n):
    return R.sample(produtos_com_saldo, n)


def vender(ctx, clientes, vendedores, produtos, deposito_id, orcamentos=28, vendas=40):
    saldos = {s['produtoId']: s for s in api.tudo('est', '/api/v1/saldos', depositoId=deposito_id)}
    com_saldo = [p for p in produtos if p['situacao'] == 'ATIVO' and p['id'] in saldos and saldos[p['id']]['quantidadeDisponivel'] > 60]
    conds = list(ctx['conds'].values())
    formas = [ctx['formas'][c] for c in ('01', '03', '04', '17') if c in ctx['formas']]
    resumo = {'orc_convertidos': 0, 'orc_enviados': 0, 'orc_aprovados': 0, 'orc_expirados': 0, 'orc_cancelados': 0, 'orc_rascunho': 0,
              'vendas_confirmadas': 0, 'vendas_canceladas': 0, 'vendas_rascunho': 0}
    for n in range(orcamentos):
        cond = R.choice(conds)
        o = api.post('vend', '/api/v1/orcamentos', {'condicoesPagamentoId': cond['id'], 'vendedorId': vendedores[n % len(vendedores)], 'clienteId': R.choice(clientes),
                                                    'validade': HOJE, 'tipoFrete': 'CIF', 'observacao': f'Orçamento demo {n + 1}'})
        for p in _itens(com_saldo, R.randint(2, 6)):
            api.post('vend', f'/api/v1/orcamentos/{o["id"]}/itens', {'produtoId': p['id'], 'quantidade': R.choice([6, 12, 24, 36]), 'valorUnitario': p['valorVenda'],
                                                                      'taxaDesconto': R.choice([0, 0, 3, 5])})
        destino = n % 7
        if destino == 6:
            resumo['orc_rascunho'] += 1
            continue
        api.post('vend', f'/api/v1/orcamentos/{o["id"]}/enviar')
        if destino == 5:
            api.post('vend', f'/api/v1/orcamentos/{o["id"]}/cancelar'); resumo['orc_cancelados'] += 1; continue
        if destino == 4:
            api.post('vend', f'/api/v1/orcamentos/{o["id"]}/expirar'); resumo['orc_expirados'] += 1; continue
        if destino == 3:
            resumo['orc_enviados'] += 1; continue
        api.post('vend', f'/api/v1/orcamentos/{o["id"]}/aprovar')
        if destino == 2:
            resumo['orc_aprovados'] += 1; continue
        v = api.post('vend', f'/api/v1/orcamentos/{o["id"]}/gerar-venda', {'empresaId': EMPRESA, 'notaFiscalTipoId': 1, 'formaPagamentoId': R.choice(formas)['id'], 'dataVenda': HOJE})
        for it in v['itens']:
            api.put('vend', f'/api/v1/vendas/{v["id"]}/itens/{it["id"]}', {'produtoId': it['produtoId'], 'depositoId': deposito_id, 'quantidade': it['quantidade'],
                                                                          'valorUnitario': it['valorUnitario'], 'taxaDesconto': it.get('taxaDesconto')})
        api.post('vend', f'/api/v1/vendas/{v["id"]}/confirmar')
        resumo['orc_convertidos'] += 1
        resumo['vendas_confirmadas'] += 1
    for n in range(vendas):
        cond = R.choice(conds)
        v = api.post('vend', '/api/v1/vendas', {'empresaId': EMPRESA, 'condicoesPagamentoId': cond['id'], 'notaFiscalTipoId': 1, 'vendedorId': vendedores[n % len(vendedores)],
                                                'clienteId': R.choice(clientes), 'formaPagamentoId': R.choice(formas)['id'], 'dataVenda': HOJE, 'tipoFrete': 'CIF',
                                                'observacao': f'Venda avulsa demo {n + 1}'})
        for p in _itens(com_saldo, R.randint(1, 7)):
            api.post('vend', f'/api/v1/vendas/{v["id"]}/itens', {'produtoId': p['id'], 'depositoId': deposito_id, 'quantidade': R.choice([1, 2, 3, 6, 12, 24]),
                                                                  'valorUnitario': p['valorVenda'], 'taxaDesconto': R.choice([0, 0, 0, 2, 5])})
        if n % 10 == 9:
            resumo['vendas_rascunho'] += 1
            continue
        api.post('vend', f'/api/v1/vendas/{v["id"]}/confirmar')
        resumo['vendas_confirmadas'] += 1
        if n % 13 == 12:
            try:
                api.post('vend', f'/api/v1/vendas/{v["id"]}/cancelar')
                resumo['vendas_canceladas'] += 1; resumo['vendas_confirmadas'] -= 1
            except api.Erro:
                pass  # cancelar só vale em rascunho (regra do backend)
    return resumo
