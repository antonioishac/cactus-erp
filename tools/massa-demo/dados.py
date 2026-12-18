"""Geradores determinísticos de dados brasileiros plausíveis (CPF/CNPJ/EAN-13 com dígito verificador válido)."""

PRIMEIROS = ['Ana', 'Bruno', 'Carla', 'Diego', 'Eduarda', 'Felipe', 'Gabriela', 'Henrique', 'Isabela', 'João', 'Karina', 'Lucas',
             'Mariana', 'Nicolas', 'Olivia', 'Paulo', 'Quésia', 'Rafael', 'Sofia', 'Thiago', 'Úrsula', 'Vinícius', 'Wesley', 'Yara', 'Zeca',
             'Beatriz', 'Caio', 'Daniela', 'Eduardo', 'Fernanda', 'Gustavo', 'Helena', 'Igor', 'Juliana', 'Leonardo', 'Márcia', 'Natália']
SOBRENOMES = ['Silva', 'Santos', 'Oliveira', 'Souza', 'Rodrigues', 'Ferreira', 'Alves', 'Pereira', 'Lima', 'Gomes', 'Costa', 'Ribeiro',
              'Martins', 'Carvalho', 'Almeida', 'Lopes', 'Soares', 'Fernandes', 'Vieira', 'Barbosa', 'Rocha', 'Dias', 'Nascimento', 'Araújo']
RAZOES = ['Mercadinho', 'Distribuidora', 'Atacadista', 'Comércio', 'Supermercado', 'Empório', 'Padaria', 'Lanchonete', 'Restaurante',
          'Bar e Petiscos', 'Hortifruti', 'Açougue', 'Farmácia', 'Papelaria', 'Casa de Carnes']
FANTASIAS = ['Boa Vista', 'Sol Nascente', 'Dois Irmãos', 'Estrela', 'Central', 'Popular', 'Brasil', 'Nova Era', 'Real', 'Aliança',
             'Horizonte', 'União', 'Planalto', 'Vale Verde', 'Ouro Fino', 'Bela Vista']
CIDADES = [('São Paulo', 'SP', 3550308, 35, 'Rua das Flores', '01310100'), ('Campinas', 'SP', 3509502, 35, 'Av. Norte-Sul', '13015000'),
           ('Rio de Janeiro', 'RJ', 3304557, 33, 'Rua da Assembleia', '20011000'), ('Belo Horizonte', 'MG', 3106200, 31, 'Av. Afonso Pena', '30130003'),
           ('Curitiba', 'PR', 4106902, 41, 'Rua XV de Novembro', '80020310'), ('Recife', 'PE', 2611606, 26, 'Av. Boa Viagem', '51011000'),
           ('Porto Alegre', 'RS', 4314902, 43, 'Av. Borges de Medeiros', '90020022'), ('Salvador', 'BA', 2927408, 29, 'Av. Sete de Setembro', '40060001')]


def _dv_cpf(nums):
    for n in (9, 10):
        s = sum(d * (n + 1 - i) for i, d in enumerate(nums[:n]))
        nums.append((s * 10 % 11) % 10)
    return nums


def cpf(r):
    return ''.join(map(str, _dv_cpf([r.randint(0, 9) for _ in range(9)])))


def cnpj(r):
    n = [r.randint(0, 9) for _ in range(8)] + [0, 0, 0, 1]
    for peso in ([5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2], [6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2]):
        s = sum(a * b for a, b in zip(n, peso))
        n.append(0 if s % 11 < 2 else 11 - s % 11)
    return ''.join(map(str, n))


def ean13(prefixo12):
    s = sum(int(c) * (3 if i % 2 else 1) for i, c in enumerate(prefixo12))
    return prefixo12 + str((10 - s % 10) % 10)


def nome_pessoa(r):
    return f'{r.choice(PRIMEIROS)} {r.choice(SOBRENOMES)} {r.choice(SOBRENOMES)}'


def endereco(r, principal=True):
    c = r.choice(CIDADES)
    return {'logradouro': c[4], 'numero': str(r.randint(10, 2500)),
            'bairro': r.choice(['Centro', 'Jardim América', 'Vila Nova', 'Santa Cruz', 'Industrial']),
            'cep': c[5], 'municipio': c[0], 'uf': c[1], 'codigoIbgeMunicipio': c[2], 'codigoIbgeUf': c[3],
            'principal': principal, 'entrega': True, 'cobranca': principal, 'correspondencia': principal}


def telefone(r):
    return {'tipoTelefone': 'CELULAR', 'numero': f'119{r.randint(70000000, 99999999)}', 'principal': True}
