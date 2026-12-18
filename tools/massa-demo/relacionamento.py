"""CRM (leads, funil, atividades, interações) e Ordem de Serviço (abertura, itens, evolução, encerramento)."""
import datetime
import random

import api

EMPRESA = 1
HOJE = datetime.date.today()
R = random.Random(2468)
EMPRESAS_LEAD = ['Padaria Pão Dourado', 'Restaurante Sabor Caseiro', 'Lanchonete Ponto Certo', 'Hotel Beira Mar', 'Escola Pequeno Príncipe', 'Clínica Vida Plena',
                 'Condomínio Jardim das Palmeiras', 'Academia Corpo Ativo', 'Buffet Festa Feliz', 'Mercearia do Zé']


def crm(clientes, vendedores):
    estagios = {e['nome']: e for e in api.tudo('crm', '/api/v1/estagios-funil')}
    ordem = [e for e in sorted(estagios.values(), key=lambda e: e['ordem'])]
    abertos = [e for e in ordem if e['tipoEncerramento'] == 'ABERTO']
    ganho = next(e for e in ordem if e['tipoEncerramento'] == 'GANHO')
    perdido = next(e for e in ordem if e['tipoEncerramento'] == 'PERDIDO')
    existentes = {l['nome'] for l in api.tudo('crm', '/api/v1/leads')}
    r = {'leads': 0, 'oportunidades': 0, 'ganhas': 0, 'perdidas': 0, 'atividades': 0, 'interacoes': 0}
    for i, emp in enumerate(EMPRESAS_LEAD * 2):
        nome = f'Contato {i + 1} - {emp}'
        if nome in existentes:
            continue
        lead = api.post('crm', '/api/v1/leads', {'nome': nome, 'nomeEmpresa': emp, 'email': f'contato{i}@lead.demo.br', 'telefone': f'1198{R.randint(1000000, 9999999)}',
                                                  'origem': R.choice(['SITE', 'INDICACAO', 'EVENTO', 'COLD_CALL', 'REDES_SOCIAIS']), 'vendedorId': vendedores[i % len(vendedores)]})
        r['leads'] += 1
        api.post('crm', '/api/v1/interacoes', {'leadId': lead['id'], 'tipo': R.choice(['LIGACAO', 'EMAIL', 'WHATSAPP']), 'descricao': 'Primeiro contato comercial'})
        r['interacoes'] += 1
        api.post('crm', '/api/v1/atividades', {'leadId': lead['id'], 'tipo': R.choice(['LIGACAO', 'VISITA', 'REUNIAO']), 'dataHora': f'{(HOJE + datetime.timedelta(days=R.randint(1, 14))).isoformat()}T13:00:00Z',
                                              'descricao': 'Apresentar condições de atacado'})
        r['atividades'] += 1
        if i % 4 == 3:
            api.post('crm', f'/api/v1/leads/{lead["id"]}/desqualificar', {'motivo': 'Sem interesse no momento'})
            continue
        if i % 4 == 0:
            continue  # lead novo
        api.post('crm', f'/api/v1/leads/{lead["id"]}/qualificar')
        op = api.post('crm', '/api/v1/oportunidades', {'leadId': lead['id'], 'vendedorId': vendedores[i % len(vendedores)], 'nome': f'Fornecimento mensal - {emp}',
                                                       'valorEstimado': R.choice([3500, 8000, 12000, 25000, 48000]), 'probabilidadePercentual': R.choice([20, 40, 60, 80]),
                                                       'dataPrevisaoFechamento': (HOJE + datetime.timedelta(days=R.randint(10, 60))).isoformat(),
                                                       'estagioFunilId': abertos[0]['id']})
        r['oportunidades'] += 1
        passos = R.randint(0, len(abertos) - 1)
        for e in abertos[1:passos + 1]:
            api.post('crm', f'/api/v1/oportunidades/{op["id"]}/mover-estagio', {'estagioFunilId': e['id']})
        if i % 4 == 2:
            api.post('crm', f'/api/v1/oportunidades/{op["id"]}/mover-estagio', {'estagioFunilId': ganho['id']}); r['ganhas'] += 1
        elif i % 8 == 1:
            api.post('crm', f'/api/v1/oportunidades/{op["id"]}/mover-estagio', {'estagioFunilId': perdido['id'], 'motivoPerda': 'Concorrente com preço menor'}); r['perdidas'] += 1
    return r


def os_(clientes, colaborador, produtos):
    status = {s['nome']: s for s in api.tudo('os', '/api/v1/os-status')}
    ordem = list(status.values())
    equips = {e['nome']: e for e in api.tudo('os', '/api/v1/os-equipamentos')}
    for nome in ('Balança Eletrônica', 'Leitor de Código de Barras', 'Impressora Térmica', 'Câmara Fria'):
        if nome not in equips:
            equips[nome] = api.post('os', '/api/v1/os-equipamentos', {'nome': nome, 'descricao': 'Equipamento de loja (demo)', 'situacao': 'ATIVO'})
    pecas = [p for p in produtos if p['situacao'] == 'ATIVO'][:6]
    r = {'os': 0, 'encerradas': 0}
    for i in range(14):
        os = api.post('os', '/api/v1/os-aberturas', {'osStatusId': ordem[0]['id'], 'empresaId': EMPRESA, 'clienteId': R.choice(clientes), 'colaboradorId': colaborador,
                                                      'dataInicio': HOJE.isoformat(), 'nomeContato': 'Responsável da loja', 'foneContato': '11988887777',
                                                      'observacaoCliente': R.choice(['Não liga', 'Display apagado', 'Fazendo ruído', 'Perda de calibração'])})
        r['os'] += 1
        api.post('os', f'/api/v1/os-aberturas/{os["id"]}/equipamentos', {'osEquipamentoId': R.choice(list(equips.values()))['id'], 'numeroSerie': f'SN{R.randint(100000, 999999)}'}) if False else None
        api.post('os', f'/api/v1/os-aberturas/{os["id"]}/itens', {'tipo': 'SERVICO', 'complemento': 'Mão de obra técnica', 'quantidade': 1, 'valorUnitario': R.choice([80, 120, 180, 250])})
        if i % 2 == 0:
            p = R.choice(pecas)
            api.post('os', f'/api/v1/os-aberturas/{os["id"]}/itens', {'tipo': 'PRODUTO', 'produtoId': p['id'], 'quantidade': R.randint(1, 3), 'valorUnitario': p['valorVenda']})
        api.post('os', f'/api/v1/os-aberturas/{os["id"]}/evolucoes', {'observacao': 'Diagnóstico realizado', 'enviarEmail': False})
        if i % 3 != 0:
            api.post('os', f'/api/v1/os-aberturas/{os["id"]}/status/{ordem[min(2, len(ordem) - 1)]["id"]}')
            api.post('os', f'/api/v1/os-aberturas/{os["id"]}/aprovar-orcamento')
        if i % 3 == 2:
            api.post('os', f'/api/v1/os-aberturas/{os["id"]}/encerrar')
            r['encerradas'] += 1
    return r
