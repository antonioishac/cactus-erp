"""Compras e estoque pelos fluxos reais: requisição -> cotação -> pedido (e avulso) -> aprovação -> recebimento (entrada no estoque)."""
import datetime
import random

import api
from cadastros import indice

HOJE = datetime.date.today().isoformat()
R = random.Random(909)
EMPRESA = 1


def depositos():
    ex = {d['codigo']: d for d in api.get('est', '/api/v1/depositos', page=0, size=50)['conteudo']}
    for cod, nome, tipo in [('LOJA', 'Depósito da Loja (PDV)', 'FILIAL'), ('CD', 'Centro de Distribuição', 'CD')]:
        if cod not in ex:
            ex[cod] = api.post('est', '/api/v1/depositos', {'empresaId': EMPRESA, 'codigo': cod, 'nome': nome, 'tipo': tipo, 'situacao': 'ATIVO'})
    return ex


def _qtd(produto):
    custo = produto.get('valorCusto') or 5
    base = 300 if custo < 3 else 120 if custo < 10 else 48 if custo < 40 else 12
    return R.choice([1, 1, 2, 3]) * base


def comprar(produtos, fornecedores, comprador, deposito_id, pedidos=24):
    """Cria `pedidos` pedidos: 1/3 via requisição+cotação, o resto avulso. Recebe a maioria (alguns parcial/pendente)."""
    ativos = [p for p in produtos if p['situacao'] == 'ATIVO']
    feitos = {'cotacao': 0, 'avulso': 0, 'recebidos': 0, 'parciais': 0, 'pendentes': 0, 'aprovados': 0}
    for n in range(pedidos):
        forn = fornecedores[n % len(fornecedores)]
        amostra = R.sample(ativos, R.randint(6, 14))
        via_cotacao = n % 3 == 0
        if via_cotacao:
            req = api.post('comp', '/api/v1/requisicoes', {'colaboradorId': comprador, 'tipo': 'EXTERNA', 'descricao': f'Reposição {n + 1}', 'dataRequisicao': HOJE,
                                                            'itens': [{'produtoId': p['id'], 'quantidade': _qtd(p)} for p in amostra]})
            cot = api.post('comp', '/api/v1/cotacoes', {'requisicaoId': req['id'], 'dataCotacao': HOJE, 'descricao': f'Cotação reposição {n + 1}'})
            escolhido = None
            for k, f in enumerate([forn, fornecedores[(n + 1) % len(fornecedores)]]):
                fc = api.post('comp', f'/api/v1/cotacoes/{cot["id"]}/fornecedores', {'fornecedorId': f, 'prazoEntrega': HOJE, 'condicoesPagamento': '30/60 dias'})
                for it, p in zip(req['itens'], amostra):
                    fator = 1 + 0.04 * k
                    api.post('comp', f'/api/v1/cotacoes/{cot["id"]}/fornecedores/{fc["id"]}/itens',
                             {'produtoId': p['id'], 'quantidade': it['quantidade'], 'valorUnitario': round(p['valorCusto'] * fator, 2)})
                if k == 0:
                    escolhido = fc
            ped = api.post('comp', f'/api/v1/cotacoes/{cot["id"]}/fornecedores/{escolhido["id"]}/gerar-pedido', {'empresaId': EMPRESA, 'tipo': 'NORMAL', 'colaboradorId': comprador})
            feitos['cotacao'] += 1
        else:
            ped = api.post('comp', '/api/v1/pedidos', {
                'empresaId': EMPRESA, 'tipo': 'NORMAL', 'fornecedorId': forn, 'colaboradorId': comprador, 'origemTipo': 'AVULSO', 'dataPedido': HOJE,
                'dataPrevistaEntrega': HOJE, 'tipoFrete': 'CIF', 'indicadorPagamento': 'A_PRAZO', 'quantidadeParcelas': R.choice([1, 2, 3]),
                'diaPrimeiroVencimento': 15, 'intervaloEntreParcelas': 30, 'observacao': f'Pedido demo {n + 1}'})
            for p in amostra:
                api.post('comp', f'/api/v1/pedidos/{ped["id"]}/itens', {'produtoId': p['id'], 'quantidade': _qtd(p), 'valorUnitario': round(p['valorCusto'] * R.uniform(0.97, 1.03), 2)})
            feitos['avulso'] += 1
        ped = api.post('comp', f'/api/v1/pedidos/{ped["id"]}/enviar')
        if ped['situacao'] == 'AGUARDANDO_APROVACAO':
            ped = api.post('comp', f'/api/v1/pedidos/{ped["id"]}/aprovar')
            feitos['aprovados'] += 1
        destino = n % 8  # 6 de 8 completos, 1 parcial, 1 pendente
        if destino == 7:
            feitos['pendentes'] += 1
            continue
        itens = []
        for it in ped['itens']:
            q = it['quantidade'] if destino != 6 else round(it['quantidade'] / 2)
            if q > 0:
                itens.append({'pedidoCompraItemId': it['id'], 'quantidadeRecebida': q, 'depositoId': deposito_id})
        api.post('comp', '/api/v1/recebimentos', {'pedidoId': ped['id'], 'dataRecebimento': HOJE, 'numeroNotaFiscal': str(5000 + n), 'observacao': 'Recebimento demo', 'itens': itens})
        feitos['parciais' if destino == 6 else 'recebidos'] += 1
    return feitos


def ajustes_e_rastreio(produtos, depositos_, usuario_aprovador=None):
    """Perdas, ajustes, transferências, lotes, séries, kit e um inventário completo."""
    ativos = [p for p in produtos if p['situacao'] == 'ATIVO']
    ok = {'perdas': 0, 'transf': 0, 'lotes': 0, 'series': 0, 'kit': 0, 'inventario': 0}
    principal, loja = depositos_['PRINCIPAL']['id'], depositos_['LOJA']['id']
    saldos = {s['produtoId']: s for s in api.tudo('est', '/api/v1/saldos', depositoId=principal)}
    # transferência do depósito principal para o da loja (abastece o PDV) dos 40 primeiros com saldo
    for p in [p for p in ativos if p['id'] in saldos and saldos[p['id']]['quantidadeDisponivel'] >= 10][:40]:
        q = max(1, int(saldos[p['id']]['quantidadeDisponivel'] * 0.6))
        t = api.post('est', '/api/v1/transferencias', {'produtoId': p['id'], 'depositoOrigemId': principal, 'depositoDestinoId': loja, 'quantidade': q, 'observacao': 'Abastecer loja (demo)'})
        api.post('est', f'/api/v1/transferencias/{t["id"]}/enviar')
        api.post('est', f'/api/v1/transferencias/{t["id"]}/receber')
        ok['transf'] += 1
    for p in R.sample([p for p in ativos if p['id'] in saldos], 8):  # perdas por quebra/vencimento (valor baixo, sem aprovação)
        api.post('est', '/api/v1/movimentos', {'produtoId': p['id'], 'depositoId': principal, 'tipoMovimento': 'PERDA', 'quantidade': 1, 'custoUnitario': p['valorCusto'],
                                               'origemTipo': 'AJUSTE_MANUAL', 'observacao': 'Quebra no manuseio (demo)'})
        ok['perdas'] += 1
    for p in [p for p in ativos if p['exigeVerificacaoIdade'] or p['produtoSubgrupoNome'] in ('Frios e Laticínios',)][:10]:  # lotes com validade
        api.post('est', '/api/v1/lotes', {'produtoId': p['id'], 'codigo': f'L{p["id"]}-{HOJE[5:7]}{HOJE[8:]}', 'dataFabricacao': '2026-11-20', 'dataValidade': '2027-03-20', 'situacao': 'ATIVO'})
        ok['lotes'] += 1
    led = next((p for p in ativos if 'LED' in p['nome']), None)
    if led:
        for s in range(1, 4):
            api.post('est', '/api/v1/numeros-serie', {'produtoId': led['id'], 'numeroSerie': f'LED9W-{HOJE.replace("-", "")}-{s:03d}', 'depositoId': principal, 'situacao': 'DISPONIVEL'})
            ok['series'] += 1
    # kit: Churrasco (cerveja + carvão não temos) -> "Kit Café da Manhã" = café + leite + biscoito
    comp = [next((p for p in ativos if k in p['nome']), None) for k in ('Café Torrado', 'Leite Integral', 'Biscoito Cream')]
    if all(comp):
        kit = api.post('cad', '/api/v1/produtos', {**{k: comp[0][k] for k in ('produtoUnidadeId', 'produtoSubgrupoId', 'ncmId', 'grupoTributarioId')},
                                                   'codigoInterno': 'DEMO-KIT1', 'nome': 'Kit Café da Manhã', 'descricaoPdv': 'KIT CAFE MANHA', 'tipoItemSped': 'MERCADORIA_PARA_REVENDA',
                                                   'valorCusto': 26.9, 'valorCompra': 26.9, 'valorVenda': 39.9, 'situacao': 'ATIVO', 'faixasPreco': [], 'imagens': []}) \
            if 'DEMO-KIT1' not in indice('cad', '/api/v1/produtos', 'codigoInterno', codigoInterno='DEMO-KIT1') else indice('cad', '/api/v1/produtos', 'codigoInterno', codigoInterno='DEMO-KIT1')['DEMO-KIT1']
        for c in comp:
            try:
                api.post('est', f'/api/v1/kits/{kit["id"]}/componentes', {'produtoComponenteId': c['id'], 'quantidade': 1})
            except api.Erro:
                pass
        ok['kit'] = 1
    return ok
