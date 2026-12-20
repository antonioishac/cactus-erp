"""Catálogo de demonstração das três lojas (cactus-tech, boutique-maria, mercadinho-cactus).

Marcas e produtos são FICTÍCIOS (sem marcas registradas). GTINs são EAN-13 com dígito verificador válido, prefixo 78999
(faixa fictícia da demo). Preços/estoques são gerados de forma determinística (semente fixa) para a massa ser reproduzível.
"""
import random


def ean13(base12):
    s = str(base12).zfill(12)
    soma = sum(int(d) * (3 if i % 2 else 1) for i, d in enumerate(s))
    return s + str((10 - soma % 10) % 10)


# --------------------------------------------------------------------------- cactus-tech
# árvore: (pai, [filhos])
TECH_ARVORE = [
    ('Periféricos', ['Teclados', 'Mouses', 'Webcams']),
    ('Áudio', ['Headsets', 'Caixas de Som']),
    ('Games', ['Controles']),
    ('Cabos e Adaptadores', ['Cabos', 'Hubs e Adaptadores']),
    ('Armazenamento', ['SSD']),
    ('Monitores', []),
    ('Wearables', ['Smartwatches']),
    ('Celular e Acessórios', ['Capas', 'Carregadores']),
]

# atributos por categoria-folha: nome -> opções (todos LISTA, obrigatórios, geram variação)
TECH_ATRIBUTOS = {
    'Teclados': {'Cor': ['Preto', 'Branco', 'Rosa', 'Azul'], 'Conectividade': ['Com fio', 'Sem fio', 'Bluetooth']},
    'Mouses': {'Cor': ['Preto', 'Branco', 'Rosa', 'Verde'], 'Conectividade': ['Com fio', 'Sem fio', 'Bluetooth']},
    'Webcams': {'Cor': ['Preto', 'Branco'], 'Resolução': ['Full HD', '2K', '4K']},
    'Headsets': {'Cor': ['Preto', 'Branco', 'Azul', 'Vermelho'], 'Conectividade': ['Com fio', 'Sem fio', 'Bluetooth']},
    'Caixas de Som': {'Cor': ['Preto', 'Azul', 'Vermelho', 'Verde'], 'Conectividade': ['Bluetooth', 'P2', 'Wi-Fi']},
    'Controles': {'Cor': ['Preto', 'Branco', 'Azul', 'Vermelho'], 'Conectividade': ['Com fio', 'Sem fio', 'Bluetooth']},
    'Cabos': {'Cor': ['Preto', 'Branco', 'Cinza'], 'Comprimento': ['1 m', '2 m', '3 m']},
    'Hubs e Adaptadores': {'Cor': ['Prata', 'Grafite'], 'Portas': ['4 portas', '7 portas', '10 portas']},
    'SSD': {'Capacidade': ['256 GB', '512 GB', '1 TB', '2 TB']},
    'Monitores': {'Tamanho': ['24"', '27"', '32"'], 'Taxa de atualização': ['75 Hz', '144 Hz', '165 Hz']},
    'Smartwatches': {'Cor': ['Preto', 'Branco', 'Rosé', 'Azul'], 'Tamanho da caixa': ['40 mm', '44 mm']},
    'Capas': {'Cor': ['Preto', 'Azul', 'Rosa', 'Verde'], 'Modelo': ['Galaxy S24', 'iPhone 15', 'Moto G84']},
    'Carregadores': {'Cor': ['Preto', 'Branco'], 'Potência': ['20 W', '45 W', '65 W']},
}

NCM = {'Teclados': '84716052', 'Mouses': '84716053', 'Webcams': '85258929', 'Headsets': '85183000', 'Caixas de Som': '85182200',
       'Controles': '95045000', 'Cabos': '85444200', 'Hubs e Adaptadores': '84733049', 'SSD': '85235110', 'Monitores': '85285200',
       'Smartwatches': '85176255', 'Capas': '39269090', 'Carregadores': '85044010'}

INTRO = {
    'Teclados': 'Teclado pensado para quem digita e joga por horas: resposta precisa, acabamento firme e teclas que não escorregam.',
    'Mouses': 'Mouse ergonômico com sensor preciso e cliques silenciosos ou táteis, para trabalho, estudo e jogos.',
    'Webcams': 'Webcam com imagem nítida e microfone embutido: reuniões, aulas e transmissões com cara de estúdio.',
    'Headsets': 'Headset com som detalhado, almofadas macias e microfone com redução de ruído para jogar, estudar e trabalhar.',
    'Caixas de Som': 'Caixa de som com graves marcantes, boa autonomia e construção resistente para levar para qualquer lugar.',
    'Controles': 'Controle com pegada confortável, gatilhos responsivos e compatibilidade ampla com PC, consoles e celular.',
    'Cabos': 'Cabo com conectores reforçados e proteção contra dobras, feito para carga rápida e transferência estável.',
    'Hubs e Adaptadores': 'Adaptador compacto em alumínio que expande as conexões do seu notebook sem abrir mão da velocidade.',
    'SSD': 'SSD de alta velocidade que acelera o boot, os jogos e a abertura de arquivos grandes, com baixo consumo e silêncio total.',
    'Monitores': 'Monitor com painel de cores vivas, bordas finas e ajustes de ergonomia para longas jornadas de trabalho e jogo.',
    'Smartwatches': 'Smartwatch com tela brilhante, monitoramento de saúde e notificações do celular direto no pulso.',
    'Capas': 'Capa com proteção contra quedas, bordas elevadas para a tela e câmera, e encaixe preciso nos botões.',
    'Carregadores': 'Carregador rápido com proteção contra sobrecarga e superaquecimento, seguro para celular, tablet e notebook.',
}

POOL = {
    'Teclados': ['Switches com vida útil de 50 milhões de acionamentos', 'Anti-ghosting completo em todas as teclas', 'Iluminação RGB com 16 efeitos e app de personalização',
                 'Teclas em PBT com acabamento texturizado', 'Base com pés ajustáveis e cabo destacável', 'Layout ABNT2 com Ç dedicado', 'Modo de jogo que bloqueia a tecla Windows', 'Memória interna para 3 perfis'],
    'Mouses': ['Sensor óptico de até 16.000 DPI', 'Switches com 20 milhões de cliques', 'Pés de PTFE para deslizar suave', 'Botões laterais programáveis', 'Peso de 62 g com estrutura vazada',
               'Memória interna de perfis', 'Roda de rolagem com passos definidos', 'Compatível com Windows, macOS e Linux'],
    'Webcams': ['Imagem Full HD com correção automática de luz', 'Microfone duplo com redução de ruído', 'Foco automático rápido', 'Tampa de privacidade integrada', 'Clipe universal e rosca para tripé',
                'Campo de visão de 90 graus', 'Plug and play, sem drivers', 'Compatível com Zoom, Meet e Teams'],
    'Headsets': ['Drivers de 50 mm com graves profundos', 'Microfone removível com cancelamento de ruído', 'Almofadas em espuma viscoelástica', 'Som surround virtual 7.1',
                 'Controle de volume no fone', 'Estrutura leve de 280 g', 'Até 40 horas de bateria nos modelos sem fio', 'Compatível com PC, PS5, Xbox e celular'],
    'Caixas de Som': ['Resistência à água e poeira IP67', 'Até 20 horas de bateria', 'Pareamento estéreo com outra caixa', 'Microfone para chamadas', 'Entrada auxiliar e cartão microSD',
                      'Alça de silicone resistente', 'Carregamento via USB-C', 'Graves reforçados por radiador passivo'],
    'Controles': ['Gatilhos analógicos com resistência ajustável', 'Vibração dupla com motores independentes', 'Bateria de até 30 horas', 'D-pad preciso de 8 direções', 'Botões extras programáveis',
                  'Compatível com PC, Android, iOS e consoles', 'Suporte para celular acoplável', 'Cabo USB-C trançado incluso'],
    'Cabos': ['Condutores de cobre puro de 24 AWG', 'Carga rápida de até 100 W', 'Transferência de dados de até 10 Gbps', 'Capa de nylon trançado resistente a 10.000 dobras',
              'Conectores com reforço antirruptura', 'Compatível com celulares, tablets e notebooks', 'Garantia estendida de 12 meses', 'Fita de velcro para organizar'],
    'Hubs e Adaptadores': ['Carcaça em alumínio que dissipa calor', 'Portas USB 3.0 de 5 Gbps', 'Saída HDMI 4K a 60 Hz', 'Leitor de cartão SD e microSD', 'Passagem de energia de até 100 W',
                           'Plug and play em Windows, macOS e Linux', 'Cabo curto e flexível', 'Design fino que cabe na mochila'],
    'SSD': ['Leitura sequencial de até 7.000 MB/s', 'Escrita de até 6.000 MB/s', 'Dissipador de calor de baixo perfil', 'Criptografia AES de 256 bits', 'Consumo reduzido, ótimo para notebooks',
            'Resistente a choques e vibração', 'Software de clonagem incluso', 'Garantia de 5 anos ou 600 TBW'],
    'Monitores': ['Painel IPS com 99% do sRGB', 'Tempo de resposta de 1 ms', 'Tecnologia FreeSync e G-Sync compatível', 'Bordas ultrafinas em três lados', 'Ajuste de altura, giro e inclinação',
                  'Entradas HDMI 2.0 e DisplayPort', 'Modo de luz azul reduzida', 'Suporte VESA 100x100'],
    'Smartwatches': ['Tela AMOLED de 1,8 polegada', 'Monitor de batimentos, sono e oxigênio no sangue', 'GPS integrado', 'Resistência à água de 5 ATM', 'Mais de 100 modos esportivos',
                     'Bateria de até 7 dias', 'Atende chamadas pelo relógio', 'Notificações de WhatsApp e e-mail'],
    'Capas': ['Proteção militar contra quedas de até 2 m', 'Bordas elevadas para tela e câmera', 'Material antiderrapante e antiamarelamento', 'Botões com resposta tátil', 'Compatível com carregamento sem fio',
              'Acabamento soft touch que não suja', 'Película traseira transparente', 'Corte preciso para todas as portas'],
    'Carregadores': ['Tecnologia GaN, 40% menor que um carregador comum', 'Power Delivery 3.0 e Quick Charge 4+', 'Proteção contra curto, sobrecarga e superaquecimento', 'Duas portas (USB-C e USB-A)',
                     'Compatível com iPhone, Android, iPad e notebooks', 'Plugue dobrável para viagem', 'Certificado INMETRO', 'Indicador LED de carga'],
}

# (categoria, marca, nome, tipo-de-ilustração, preço, extra-ilustração, cores, valores-da-2ª-dimensão[(valor, acréscimo)], popular?)
T = []


def t(cat, marca, nome, tipo, preco, extra, cores, dim2, pop=False, **kw):
    T.append(dict(cat=cat, marca=marca, nome=nome, tipo=tipo, preco=preco, extra=extra, cores=cores, dim2=dim2, pop=pop, **kw))


# Teclados
t('Teclados', 'Vortex', 'Teclado Mecânico Vortex K87 RGB TKL', 'teclado', 289.9, {'modo': 'tkl'}, ['Preto', 'Branco'], [('Com fio', 0)], True)
t('Teclados', 'Vortex', 'Teclado Mecânico Vortex K65 Mini 65% Hot-Swap', 'teclado', 349.9, {'modo': 'compacto'}, ['Preto', 'Rosa'], [('Com fio', 0), ('Bluetooth', 90)], True)
t('Teclados', 'Nexa', 'Teclado Gamer Nexa Storm Full Size ABNT2', 'teclado', 199.9, {'modo': 'completo'}, ['Preto'], [('Com fio', 0)])
t('Teclados', 'Nexa', 'Teclado Sem Fio Nexa Slim Office', 'teclado', 159.9, {'modo': 'completo', 'accent': (60, 110, 220)}, ['Branco', 'Preto'], [('Sem fio', 0), ('Bluetooth', 30)])
t('Teclados', 'Kryo', 'Teclado Mecânico Kryo Frost 75% Wireless', 'teclado', 459.9, {'modo': 'compacto', 'accent': (124, 58, 237)}, ['Branco', 'Azul'], [('Sem fio', 0), ('Bluetooth', 0)], promo=True)
# Mouses
t('Mouses', 'Vortex', 'Mouse Gamer Vortex M7 Pro 16000 DPI', 'mouse', 189.9, {}, ['Preto', 'Branco'], [('Com fio', 0), ('Sem fio', 120)], True)
t('Mouses', 'Nexa', 'Mouse Sem Fio Nexa Ergo Vertical', 'mouse', 139.9, {'accent': (60, 110, 220)}, ['Preto'], [('Sem fio', 0), ('Bluetooth', 20)], True)
t('Mouses', 'Kryo', 'Mouse Ultraleve Kryo Feather 58 g', 'mouse', 329.9, {'accent': (236, 90, 150)}, ['Branco', 'Rosa'], [('Sem fio', 0)], promo=True)
t('Mouses', 'Pulsar', 'Mouse Bluetooth Pulsar Silent Click', 'mouse', 89.9, {}, ['Preto', 'Verde'], [('Bluetooth', 0), ('Sem fio', 10)], True)
t('Mouses', 'Pulsar', 'Mouse Pad Gamer Pulsar XXL 90x40 cm', 'mouse', 79.9, {'accent': (249, 115, 22)}, ['Preto'], [('Com fio', 0)], esgotado=True)
# Webcams
t('Webcams', 'Lumo', 'Webcam Lumo Clear Full HD 1080p', 'webcam', 179.9, {}, ['Preto'], [('Full HD', 0)], True)
t('Webcams', 'Lumo', 'Webcam Lumo Stream 2K com Foco Automático', 'webcam', 299.9, {'accent': (60, 110, 220)}, ['Preto', 'Branco'], [('2K', 0)], promo=True)
t('Webcams', 'Orbit', 'Webcam Orbit Ultra 4K com Microfone Duplo', 'webcam', 549.9, {'accent': (236, 90, 150)}, ['Preto'], [('4K', 0)])
t('Webcams', 'Orbit', 'Webcam Orbit Go Compacta com Tampa', 'webcam', 119.9, {}, ['Branco', 'Preto'], [('Full HD', 0)], pop=False)
t('Webcams', 'Nexa', 'Webcam Nexa Class HD 720p', 'webcam', 89.9, {'accent': (249, 115, 22)}, ['Preto'], [('Full HD', 20)], esgotado=True)
# Headsets
t('Headsets', 'Vortex', 'Headset Gamer Vortex H9 Surround 7.1', 'headset', 259.9, {}, ['Preto', 'Vermelho'], [('Com fio', 0)], True)
t('Headsets', 'Kryo', 'Headset Sem Fio Kryo Aura Pro 40h', 'headset', 499.9, {'accent': (124, 58, 237)}, ['Preto', 'Branco'], [('Sem fio', 0), ('Bluetooth', 60)], True, promo=True)
t('Headsets', 'AuraPlay', 'Headset AuraPlay Cloud Leve 280 g', 'headset', 189.9, {'accent': (60, 110, 220)}, ['Azul', 'Preto'], [('Com fio', 0), ('Sem fio', 110)])
t('Headsets', 'Nexa', 'Fone Bluetooth Nexa Beat Over-Ear ANC', 'headset', 379.9, {'mic': False, 'accent': (236, 90, 150)}, ['Branco', 'Preto'], [('Bluetooth', 0)], True)
t('Headsets', 'Pulsar', 'Headset Pulsar Mini Criança com Limitador', 'headset', 99.9, {'mic': False, 'accent': (22, 163, 74)}, ['Azul', 'Vermelho'], [('Com fio', 0)])
# Caixas de Som
t('Caixas de Som', 'Orbit', 'Caixa de Som Bluetooth Orbit Boom 30 W IP67', 'caixa_som', 349.9, {}, ['Azul', 'Preto'], [('Bluetooth', 0)], True)
t('Caixas de Som', 'Orbit', 'Caixa de Som Orbit Mini 10 W Portátil', 'caixa_som', 119.9, {'accent': (249, 115, 22)}, ['Vermelho', 'Verde', 'Preto'], [('Bluetooth', 0)], True)
t('Caixas de Som', 'Nexa', 'Caixa de Som Nexa Party 60 W com Luzes', 'caixa_som', 689.9, {'accent': (236, 90, 150)}, ['Preto'], [('Bluetooth', 0), ('P2', 0)], promo=True)
t('Caixas de Som', 'Lumo', 'Caixa Inteligente Lumo Home Wi-Fi', 'caixa_som', 429.9, {'accent': (60, 110, 220)}, ['Preto', 'Azul'], [('Wi-Fi', 0)])
t('Caixas de Som', 'Pulsar', 'Caixa de Som Pulsar PC 2.0 USB', 'caixa_som', 79.9, {}, ['Preto'], [('P2', 0)], esgotado=True)
# Controles
t('Controles', 'AuraPlay', 'Controle Sem Fio AuraPlay Pro PC/Android', 'controle', 229.9, {}, ['Preto', 'Branco'], [('Sem fio', 0), ('Bluetooth', 0)], True)
t('Controles', 'AuraPlay', 'Controle AuraPlay Hall Effect sem Drift', 'controle', 349.9, {'accent': (249, 115, 22), 'botoes_cor': False}, ['Preto', 'Vermelho'], [('Sem fio', 0)], True, promo=True)
t('Controles', 'Vortex', 'Controle Gamer Vortex G2 com Fio USB', 'controle', 119.9, {}, ['Preto'], [('Com fio', 0)])
t('Controles', 'Kryo', 'Controle Kryo Mobile com Suporte de Celular', 'controle', 169.9, {'accent': (236, 90, 150)}, ['Branco', 'Azul'], [('Bluetooth', 0)])
t('Controles', 'Nexa', 'Controle Retrô Nexa 8-Bit Sem Fio', 'controle', 99.9, {'botoes_cor': True}, ['Branco'], [('Sem fio', 0)], esgotado=True)
# Cabos
t('Cabos', 'Volt', 'Cabo USB-C para USB-C Volt 100 W', 'cabo', 49.9, {'tipo': 'usbc'}, ['Preto', 'Branco'], [('1 m', 0), ('2 m', 15)], True)
t('Cabos', 'Volt', 'Cabo HDMI 2.1 Volt 8K Trançado', 'cabo', 79.9, {'tipo': 'hdmi'}, ['Preto'], [('1 m', 0), ('2 m', 20), ('3 m', 40)], True)
t('Cabos', 'Volt', 'Cabo Lightning Volt MFi Reforçado', 'cabo', 59.9, {'tipo': 'lightning'}, ['Branco', 'Cinza'], [('1 m', 0), ('2 m', 15)], promo=True)
t('Cabos', 'Nexa', 'Cabo USB-A para USB-C Nexa Carga Rápida', 'cabo', 29.9, {'tipo': 'usbc'}, ['Preto', 'Cinza'], [('1 m', 0), ('2 m', 8), ('3 m', 16)], True)
t('Cabos', 'Nexa', 'Cabo DisplayPort 1.4 Nexa 144 Hz', 'cabo', 69.9, {'tipo': 'hdmi'}, ['Preto'], [('1 m', 0), ('2 m', 18)])
# Hubs e Adaptadores
t('Hubs e Adaptadores', 'Orbit', 'Hub USB-C 7 em 1 Orbit HDMI 4K', 'hub', 219.9, {'portas': 4}, ['Prata', 'Grafite'], [('7 portas', 0)], True)
t('Hubs e Adaptadores', 'Orbit', 'Hub USB 3.0 Orbit 4 Portas com Chave', 'hub', 59.9, {'portas': 4}, ['Grafite'], [('4 portas', 0), ('7 portas', 40)])
t('Hubs e Adaptadores', 'Volt', 'Adaptador USB-C para Ethernet Gigabit Volt', 'hub', 89.9, {'portas': 2}, ['Prata'], [('4 portas', 0)], promo=True)
t('Hubs e Adaptadores', 'Volt', 'Docking Station Volt 10 em 1 Dual Monitor', 'hub', 549.9, {'portas': 4}, ['Grafite', 'Prata'], [('10 portas', 0)])
t('Hubs e Adaptadores', 'Nexa', 'Adaptador HDMI para VGA Nexa com Áudio', 'hub', 49.9, {'portas': 2}, ['Preto' if False else 'Grafite'], [('4 portas', 0)], esgotado=True)
# SSD
t('SSD', 'Zenith', 'SSD NVMe Zenith Z5 Gen4', 'ssd', 349.9, {}, [], [('256 GB', 0), ('512 GB', 150), ('1 TB', 360), ('2 TB', 820)], True)
t('SSD', 'Zenith', 'SSD NVMe Zenith Z3 com Dissipador', 'ssd', 279.9, {'accent': (249, 115, 22)}, [], [('512 GB', 0), ('1 TB', 210), ('2 TB', 560)], True, promo=True)
t('SSD', 'Trion', 'SSD SATA Trion Core 2,5 polegadas', 'ssd', 149.9, {'accent': (60, 110, 220)}, [], [('256 GB', 0), ('512 GB', 90), ('1 TB', 230)], True)
t('SSD', 'Trion', 'SSD Externo Portátil Trion Rugged USB-C', 'ssd', 429.9, {'accent': (22, 163, 74)}, [], [('512 GB', 0), ('1 TB', 260), ('2 TB', 640)])
t('SSD', 'Zenith', 'SSD M.2 Zenith Lite 128 GB Notebook', 'ssd', 119.9, {}, [], [('256 GB', 0)], esgotado=True)
# Monitores
t('Monitores', 'Lumo', 'Monitor Gamer Lumo 27" IPS 165 Hz QHD', 'monitor', 1699.9, {}, [], [('27"', 0), ('32"', 700)], True)
t('Monitores', 'Lumo', 'Monitor Lumo Office 24" Full HD Bordas Finas', 'monitor', 699.9, {'accent': (60, 110, 220)}, [], [('24"', 0), ('27"', 250)], True, promo=True)
t('Monitores', 'Trion', 'Monitor Curvo Trion 32" 144 Hz Ultrawide', 'monitor', 2399.9, {'accent': (124, 58, 237)}, [], [('32"', 0)])
t('Monitores', 'Trion', 'Monitor Portátil Trion 15,6" USB-C', 'monitor', 899.9, {'accent': (249, 115, 22)}, [], [('24"', 0)], esgotado=True)
t('Monitores', 'Orbit', 'Monitor Orbit Pro 4K 27" para Design', 'monitor', 2799.9, {'accent': (236, 90, 150)}, [], [('27"', 0), ('32"', 900)])
# Smartwatches
t('Smartwatches', 'Pulsar', 'Smartwatch Pulsar Fit 2 AMOLED', 'relogio', 399.9, {}, ['Preto', 'Rosé'], [('40 mm', 0), ('44 mm', 40)], True, promo=True)
t('Smartwatches', 'Pulsar', 'Smartwatch Pulsar Sport GPS 5 ATM', 'relogio', 699.9, {'accent': (249, 115, 22)}, ['Preto', 'Azul'], [('44 mm', 0)], True)
t('Smartwatches', 'Orbit', 'Smartband Orbit Slim Monitor de Saúde', 'relogio', 149.9, {'accent': (22, 163, 74)}, ['Preto', 'Branco'], [('40 mm', 0)], True)
t('Smartwatches', 'Lumo', 'Smartwatch Lumo Classic com Pulseira Metálica', 'relogio', 899.9, {'accent': (212, 170, 70)}, ['Preto', 'Branco'], [('40 mm', 0), ('44 mm', 50)])
t('Smartwatches', 'Kryo', 'Smartwatch Kryo Kids com GPS e Chamadas', 'relogio', 329.9, {'accent': (236, 90, 150)}, ['Rosé', 'Azul'], [('40 mm', 0)])
# Capas
t('Capas', 'Shield', 'Capa Anti-Impacto Shield Armor', 'capinha', 59.9, {}, ['Preto', 'Azul'], [('Galaxy S24', 0), ('iPhone 15', 10)], True)
t('Capas', 'Shield', 'Capa Transparente Shield Air Slim', 'capinha', 39.9, {}, ['Rosa', 'Verde'], [('iPhone 15', 0), ('Moto G84', 0)], True)
t('Capas', 'Shield', 'Capa Carteira Shield Wallet com Porta-Cartão', 'capinha', 89.9, {}, ['Preto', 'Verde'], [('Galaxy S24', 0), ('iPhone 15', 0)], promo=True)
t('Capas', 'Nexa', 'Capa MagSafe Nexa Soft Touch', 'capinha', 79.9, {}, ['Azul', 'Rosa'], [('iPhone 15', 0)])
t('Capas', 'Nexa', 'Capa Nexa Rugged com Anel de Apoio', 'capinha', 69.9, {}, ['Preto', 'Verde'], [('Moto G84', 0), ('Galaxy S24', 10)], esgotado=True)
# Carregadores
t('Carregadores', 'Volt', 'Carregador GaN Volt 65 W 2 Portas', 'hub', 179.9, {'portas': 2}, ['Preto', 'Branco'], [('65 W', 0), ('45 W', -40)], True)
t('Carregadores', 'Volt', 'Carregador Turbo Volt 20 W USB-C', 'hub', 69.9, {'portas': 2}, ['Branco', 'Preto'], [('20 W', 0)], True)
t('Carregadores', 'Orbit', 'Carregador Sem Fio Orbit 15 W Base Magnética', 'hub', 129.9, {'portas': 2}, ['Preto', 'Branco'], [('20 W', 0)], promo=True)
t('Carregadores', 'Orbit', 'Carregador Veicular Orbit 45 W Dual USB-C', 'hub', 99.9, {'portas': 2}, ['Preto'], [('45 W', 0)])
t('Carregadores', 'Nexa', 'Power Bank Nexa 20.000 mAh com Display', 'hub', 249.9, {'portas': 4}, ['Preto', 'Branco'], [('45 W', 0), ('65 W', 80)], True)

# --------------------------------------------------------------------------- boutique-maria
MODA_CATS = ['Vestidos', 'Blusas e Camisetas', 'Calças', 'Saias', 'Calçados', 'Bolsas', 'Jaquetas e Casacos']
MODA_ATRIBUTOS = {  # além de Tamanho/Cor (Vestidos já existe com ids 1 e 2)
    'Calçados': {'Tamanho': ['35', '36', '37', '38', '39', '40'], 'Cor': ['Branco', 'Preto', 'Rosa', 'Caramelo']},
    'Bolsas': {'Cor': ['Preto', 'Caramelo', 'Vinho', 'Off-white'], 'Tamanho': ['Único']},
}
MODA_PADRAO = {'Tamanho': ['P', 'M', 'G', 'GG'], 'Cor': ['Preto', 'Branco', 'Azul', 'Vinho', 'Verde-musgo', 'Estampado', 'Off-white', 'Jeans', 'Rosa', 'Caramelo', 'Bege']}
M = []


def m(cat, nome, tipo, preco, cores, tamanhos, extra=None, promo=False, pop=False, esgotado=False, desc=''):
    M.append(dict(cat=cat, nome=nome, tipo=tipo, preco=preco, cores=cores, tamanhos=tamanhos, extra=extra or {}, promo=promo, pop=pop, esgotado=esgotado, desc=desc))


P4, P3 = ['P', 'M', 'G', 'GG'], ['P', 'M', 'G']
m('Vestidos', 'Vestido Midi Alcinha Vinho', 'vestido', 229.9, ['Vinho', 'Preto'], P4, pop=True, desc='Vestido midi em viscose com alças ajustáveis, forro e saia fluida que marca a cintura.')
m('Vestidos', 'Vestido Longo Floral Verão', 'vestido', 259.9, ['Estampado', 'Azul'], P4, {'estampa': 'floral'}, promo=True, pop=True, desc='Longo estampado em crepe leve, ideal para dias quentes e eventos ao ar livre.')
m('Vestidos', 'Vestido Curto Bolinhas Retrô', 'vestido', 179.9, ['Preto', 'Vinho'], P3, {'estampa': 'bolinhas'}, desc='Curto com estampa de bolinhas e cintura marcada, inspirado nos anos 60.')
m('Vestidos', 'Vestido Tubinho Alfaiataria', 'vestido', 289.9, ['Preto', 'Off-white'], P4, desc='Tubinho em alfaiataria com elastano, elegante para o trabalho.')
m('Vestidos', 'Vestido Listrado Casual', 'vestido', 149.9, ['Azul', 'Branco'], P4, {'estampa': 'listras'}, desc='Vestido casual listrado em malha de algodão, super confortável.')
m('Vestidos', 'Vestido Festa Cetim', 'vestido', 349.9, ['Vinho', 'Verde-musgo'], P3, promo=True, esgotado=False, desc='Vestido de cetim com caimento acinturado para festas e formaturas.')
m('Vestidos', 'Vestido Chemise Linho', 'vestido', 239.9, ['Bege', 'Off-white'], P4, desc='Chemise em linho com botões frontais e cinto de amarração.')
m('Vestidos', 'Vestido Mini Tricô', 'vestido', 199.9, ['Caramelo', 'Preto'], P3, esgotado=True, desc='Mini em tricô macio com gola alta, perfeito para meia-estação.')
m('Blusas e Camisetas', 'Camiseta Básica Algodão Premium', 'camiseta', 69.9, ['Branco', 'Preto', 'Azul'], P4, pop=True, desc='Camiseta em algodão penteado 30.1, modelagem reta e costura reforçada.')
m('Blusas e Camisetas', 'Camiseta Oversized Estampada', 'camiseta', 89.9, ['Preto', 'Off-white'], P3, {'estampa': 'listras'}, promo=True, pop=True, desc='Oversized com ombro caído e estampa exclusiva, 100% algodão.')
m('Blusas e Camisetas', 'Blusa Manga Longa Canelada', 'camiseta', 99.9, ['Bege', 'Preto'], P4, {'mangas': 'longa'}, desc='Blusa de malha canelada com elastano, modela o corpo sem apertar.')
m('Blusas e Camisetas', 'Camisa Social Feminina Linho', 'camiseta', 159.9, ['Branco', 'Azul'], P4, {'mangas': 'longa'}, desc='Camisa social em mistura de linho, toque fresco e caimento solto.')
m('Blusas e Camisetas', 'Blusa Ombro a Ombro Floral', 'camiseta', 119.9, ['Estampado', 'Branco'], P3, {'estampa': 'floral'}, promo=True, desc='Blusa de viscose com ombros à mostra e elástico no decote.')
m('Blusas e Camisetas', 'Camiseta Baby Look Listrada', 'camiseta', 59.9, ['Azul', 'Vinho'], P3, {'estampa': 'listras'}, desc='Baby look de algodão com listras clássicas.')
m('Blusas e Camisetas', 'Suéter Tricô Gola Redonda', 'camiseta', 189.9, ['Caramelo', 'Verde-musgo'], P4, {'mangas': 'longa'}, pop=True, desc='Suéter em tricô de fio macio, aquece sem pesar.')
m('Blusas e Camisetas', 'Regata Básica Canelada', 'camiseta', 49.9, ['Branco', 'Preto', 'Rosa'], P4, esgotado=True, desc='Regata canelada de algodão, peça curinga do guarda-roupa.')
m('Calças', 'Calça Jeans Reta Cintura Alta', 'calca', 219.9, ['Jeans', 'Preto'], P4, pop=True, desc='Jeans com 2% de elastano, cintura alta e lavagem média.')
m('Calças', 'Calça Wide Leg Alfaiataria', 'calca', 259.9, ['Preto', 'Bege'], P4, promo=True, desc='Pantalona em alfaiataria com cós alto e vinco frontal.')
m('Calças', 'Calça Jogger Moletom', 'calca', 129.9, ['Preto', 'Verde-musgo'], P4, desc='Jogger de moletom flanelado com punho e bolsos laterais.')
m('Calças', 'Calça Skinny Preta', 'calca', 189.9, ['Preto'], P4, desc='Skinny de sarja com elastano, ótima para o dia a dia.')
m('Calças', 'Calça Cargo Utilitária', 'calca', 239.9, ['Verde-musgo', 'Bege'], P3, pop=True, desc='Cargo com bolsos laterais amplos e ajuste na barra.')
m('Calças', 'Calça Linho Cropped', 'calca', 199.9, ['Off-white', 'Bege'], P4, esgotado=True, desc='Cropped de linho, fresca e elegante.')
m('Saias', 'Saia Midi Plissada', 'saia', 169.9, ['Rosa', 'Preto'], P4, pop=True, desc='Plissada com elástico na cintura e caimento fluido.')
m('Saias', 'Saia Jeans Curta', 'saia', 139.9, ['Jeans'], P4, desc='Saia jeans com botões frontais e barra desfiada.')
m('Saias', 'Saia Lápis Alfaiataria', 'saia', 179.9, ['Preto', 'Vinho'], P3, promo=True, desc='Lápis com fenda traseira, ideal para o escritório.')
m('Saias', 'Saia Estampada Floral Longa', 'saia', 189.9, ['Estampado'], P4, {'estampa': 'floral'}, desc='Longa com estampa floral e cós com elástico largo.')
m('Saias', 'Saia Bolinhas Godê', 'saia', 159.9, ['Preto', 'Azul'], P3, {'estampa': 'bolinhas'}, desc='Godê rodada com estampa de bolinhas.')
m('Calçados', 'Tênis Casual Branco Plataforma', 'tenis', 249.9, ['Branco', 'Preto'], ['36', '37', '38', '39'], pop=True, desc='Tênis casual com sola plataforma, palmilha macia e cabedal vegano.')
m('Calçados', 'Tênis Esportivo Leve Run', 'tenis', 279.9, ['Rosa', 'Azul'], ['35', '36', '37', '38'], {'accent': (236, 90, 150)}, promo=True, desc='Tênis de corrida com cabedal respirável e amortecimento em EVA.')
m('Calçados', 'Tênis Cano Alto Lona', 'tenis', 199.9, ['Preto', 'Branco'], ['36', '37', '38', '39', '40'], desc='Cano alto em lona resistente, clássico atemporal.')
m('Calçados', 'Tênis Chunky Retrô', 'tenis', 329.9, ['Off-white', 'Caramelo'], ['36', '37', '38', '39'], pop=True, desc='Chunky com solado alto e detalhes em camurça.')
m('Calçados', 'Tênis Slip-On Confort', 'tenis', 149.9, ['Preto', 'Bege'], ['36', '37', '38', '39', '40'], esgotado=True, desc='Slip-on sem cadarço com elástico lateral.')
m('Calçados', 'Tênis Treino Feminino Fit', 'tenis', 259.9, ['Preto', 'Rosa'], ['35', '36', '37', '38'], desc='Estável e flexível para academia e funcional.')
m('Bolsas', 'Bolsa Tote Couro Ecológico', 'bolsa', 289.9, ['Caramelo', 'Preto'], ['Único'], pop=True, desc='Tote espaçosa com forro interno e bolso com zíper.')
m('Bolsas', 'Bolsa Transversal Mini', 'bolsa', 159.9, ['Vinho', 'Preto', 'Off-white'], ['Único'], promo=True, desc='Mini bag com alça regulável e fecho magnético.')
m('Bolsas', 'Bolsa Baguete Metal', 'bolsa', 219.9, ['Preto', 'Caramelo'], ['Único'], desc='Baguete com ferragens douradas e alça de mão.')
m('Bolsas', 'Mochila Urbana Impermeável', 'bolsa', 249.9, ['Preto', 'Verde-musgo'], ['Único'], pop=True, desc='Mochila com compartimento para notebook de 15 polegadas.')
m('Bolsas', 'Bolsa Bucket Camurça', 'bolsa', 239.9, ['Caramelo', 'Vinho'], ['Único'], esgotado=True, desc='Bucket em camurça sintética com cordão ajustável.')
m('Jaquetas e Casacos', 'Jaqueta Jeans Oversized', 'jaqueta', 299.9, ['Jeans', 'Preto'], P4, pop=True, desc='Jaqueta jeans oversized com bolsos frontais e botões metálicos.')
m('Jaquetas e Casacos', 'Casaco Sobretudo Lã Batida', 'jaqueta', 549.9, ['Caramelo', 'Preto'], P3, promo=True, desc='Sobretudo longo em lã batida com forro de cetim.')
m('Jaquetas e Casacos', 'Jaqueta Bomber Verde-musgo', 'jaqueta', 319.9, ['Verde-musgo', 'Preto'], P4, desc='Bomber com elástico na barra e punhos canelados.')
m('Jaquetas e Casacos', 'Blazer Alfaiataria Estruturado', 'jaqueta', 389.9, ['Preto', 'Bege'], P4, pop=True, desc='Blazer com ombreiras leves e botão único.')

# --------------------------------------------------------------------------- mercadinho-cactus
MERC_CATS = ['Mercearia', 'Bebidas', 'Matinais e Doces']
MERC_ATRIBUTOS = {'Mercearia': {'Embalagem': ['500 g', '1 kg', '5 kg']}, 'Bebidas': {'Embalagem': ['350 ml', '1 L', '2 L']}, 'Matinais e Doces': {'Embalagem': ['200 g', '400 g', '1 kg']}}
F = []


def f(cat, nome, marca, tipo, cor, rotulo, preco, embs, gtin_real=None, pop=False, promo=False):
    F.append(dict(cat=cat, nome=nome, marca=marca, tipo=tipo, cor=cor, rotulo=rotulo, preco=preco, embs=embs, gtin_real=gtin_real, pop=pop, promo=promo))


f('Mercearia', 'Arroz Agulhinha Tipo 1', 'Campo Verde', 'pacote', 'Verde', 'ARROZ', 6.9, [('1 kg', 0), ('5 kg', 25)], pop=True)
f('Mercearia', 'Feijão Carioca Selecionado', 'Campo Verde', 'pacote', 'Caramelo', 'FEIJÃO', 8.5, [('1 kg', 0)], pop=True)
f('Mercearia', 'Macarrão Espaguete Grano Duro', 'Massa Nobre', 'pacote', 'Amarelo', 'MASSA', 4.9, [('500 g', 0)])
f('Mercearia', 'Azeite de Oliva Extra Virgem', 'Oliveira', 'garrafa', 'Verde-musgo', 'AZEITE', 32.9, [('500 g', 0), ('1 kg', 28)], promo=True)
f('Mercearia', 'Açúcar Refinado', 'Doce Vida', 'pacote', 'Azul', 'AÇÚCAR', 4.5, [('1 kg', 0), ('5 kg', 15)])
f('Bebidas', 'Suco de Laranja Integral', 'Pomar', 'garrafa', 'Laranja', 'SUCO', 9.9, [('1 L', 0), ('2 L', 7)], pop=True)
f('Bebidas', 'Refrigerante Guaraná', 'Serra Azul', 'lata', 'Verde', 'GUARANÁ', 4.2, [('350 ml', 0)], pop=True, promo=True)
f('Bebidas', 'Água Mineral sem Gás', 'Fonte Clara', 'garrafa', 'Azul', 'ÁGUA', 2.9, [('1 L', 0), ('2 L', 1.5)])
f('Mercearia', 'Café Torrado e Moído', 'Grão Dourado', 'pacote', 'Vinho', 'CAFÉ', 18.9, [('500 g', 0), ('1 kg', 16)], pop=True)
f('Bebidas', 'Chá Mate Gelado', 'Serra Azul', 'lata', 'Amarelo', 'CHÁ MATE', 4.8, [('350 ml', 0)])
f('Matinais e Doces', 'Cereal Matinal Milho', 'Bom Dia', 'caixinha', 'Laranja', 'CEREAL', 12.9, [('200 g', 0), ('400 g', 9)], pop=True)
f('Matinais e Doces', 'Mel Silvestre Puro', 'Colmeia', 'frasco', 'Amarelo', 'MEL', 21.9, [('200 g', 0), ('400 g', 18)], promo=True)
f('Matinais e Doces', 'Granola Tradicional', 'Bom Dia', 'pacote', 'Caramelo', 'GRANOLA', 14.9, [('200 g', 0), ('1 kg', 35)])
f('Matinais e Doces', 'Geleia de Morango', 'Colmeia', 'frasco', 'Vermelho', 'MORANGO', 11.9, [('200 g', 0)])


def rnd(seed):
    return random.Random(seed)
