"""Sobe/derruba o ERP local (jars do cactus-erp-sistema) para a massa de demonstração.

Uso: python stack.py subir|derrubar [servico ...]
Variáveis: CACTUS_RABBITMQ_USER/CACTUS_RABBITMQ_PASSWORD (RabbitMQ local), STACK_LOGS (pasta dos logs).
Só mexe nos processos que ele mesmo sobe (pela porta de cada serviço).
"""
import os, subprocess, sys, time, socket

RAIZ = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..', 'cactus-erp-sistema'))
LOGS = os.environ.get('STACK_LOGS', os.path.join(os.path.dirname(__file__), 'logs'))
SERVICOS = {  # porta: módulo
    8082: 'seguranca-service', 8081: 'cadastro-base-service', 8083: 'controle-estoque-service',
    8084: 'gestao-compras-service', 8085: 'gestao-documentos-service', 8086: 'business-intelligence-service',
    8087: 'sincronizacao-service', 8088: 'vendas-service', 8089: 'fiscal-service', 8090: 'os-service',
    8091: 'crm-service', 8092: 'loja-virtual-service', 8093: 'financeiro-service', 8094: 'contabilidade-service', 8096: 'agentes-service',
    8097: 'producao-service',
}

# Pool Hikari pequeno só neste ambiente local: ~15 JVMs com pool 10 estouravam as 151 conexões
# do cactus-mysql. Não vale para produção (application.yml e deploy/ ficam como estão).
POOL_LOCAL = {'SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE': '3', 'SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE': '1'}
# Profile por serviço. A loja usa o gateway SIMULADOR (padrão), que só sobe com dev/test; fora disso o serviço
# recusa iniciar. Os demais serviços continuam sem profile, como antes.
ENV_POR_SERVICO = {'loja-virtual-service': {'SPRING_PROFILES_ACTIVE': 'dev'}}


def aberta(porta):
    with socket.socket() as s:
        s.settimeout(0.5)
        return s.connect_ex(('127.0.0.1', porta)) == 0


def pid_da_porta(porta):
    out = subprocess.run(['powershell', '-NoProfile', '-Command',
                          f"(Get-NetTCPConnection -LocalPort {porta} -State Listen -ErrorAction SilentlyContinue).OwningProcess"],
                         capture_output=True, text=True).stdout.split()
    return [p for p in out if p.isdigit()]


def subir(nomes):
    os.makedirs(LOGS, exist_ok=True)
    pendentes = []
    for porta, nome in SERVICOS.items():
        if nomes and nome not in nomes or aberta(porta):
            continue
        jar = os.path.join(RAIZ, nome, 'target', f'{nome}-0.1.0-SNAPSHOT.jar')
        log = open(os.path.join(LOGS, nome + '.log'), 'w', encoding='utf-8', errors='replace')
        subprocess.Popen(['java', '-jar', jar], stdout=log, stderr=subprocess.STDOUT,
                         env={**os.environ, **POOL_LOCAL, **ENV_POR_SERVICO.get(nome, {})},
                         creationflags=0x00000008 | 0x00000200)  # destacado, não morre com o shell
        pendentes.append((porta, nome))
        if nome == 'seguranca-service':  # os demais baixam as chaves dele ao subir
            esperar([(porta, nome)])
            pendentes.pop()
    esperar(pendentes)


def esperar(pendentes, limite=240):
    fim = time.time() + limite
    for porta, nome in pendentes:
        while not aberta(porta) and time.time() < fim:
            time.sleep(2)
        print(nome, 'ok' if aberta(porta) else 'NAO SUBIU', flush=True)


def derrubar(nomes):
    for porta, nome in SERVICOS.items():
        if nomes and nome not in nomes:
            continue
        for pid in pid_da_porta(porta):
            subprocess.run(['powershell', '-NoProfile', '-Command', f'Stop-Process -Id {pid} -Force'])
            print(nome, 'parado')


if __name__ == '__main__':
    acao, *alvos = sys.argv[1:] or ['subir']
    {'subir': subir, 'derrubar': derrubar}[acao](set(alvos))
