class Variante {
  Variante.de(Map<String, dynamic> j)
    : id = j['id'],
      sku = j['sku'] ?? '',
      preco = j['precoPromocional'] ?? j['precoVenda'] ?? 0,
      disponivel = j['disponivel'] ?? false,
      nome = [for (final a in j['atributos'] ?? []) a['valor']].join(' · ');

  final int id;
  final String sku, nome;
  final num preco;
  final bool disponivel;
}

class Produto {
  Produto.de(Map<String, dynamic> j)
    : id = j['id'],
      nome = j['nome'] ?? '',
      descricao = j['descricao'],
      preco = j['precoAPartirDe'],
      disponivel = j['disponivel'] ?? false,
      imagens = List<int>.from(j['imagens'] ?? []),
      variantes = [for (final v in j['variantes'] ?? []) Variante.de(v)];

  final int id;
  final String nome;
  final String? descricao;
  final num? preco;
  final bool disponivel;
  final List<int> imagens;
  final List<Variante> variantes;
}

class ItemCarrinho {
  ItemCarrinho.de(Map<String, dynamic> j)
    : id = j['id'],
      varianteId = j['varianteProdutoLojaId'],
      nome = j['nomeProduto'] ?? '',
      quantidade = j['quantidade'] ?? 0,
      precoUnitario = j['precoUnitario'] ?? 0,
      total = j['valorTotal'] ?? 0;

  final int id, varianteId;
  final String nome;
  final num quantidade, precoUnitario, total;
}

class Carrinho {
  Carrinho.de(Map<String, dynamic> j)
    : token = j['token'],
      aberto = j['situacao'] == 'ABERTO',
      total = j['valorTotal'] ?? 0,
      itens = [for (final i in j['itens'] ?? []) ItemCarrinho.de(i)];

  final String token;
  final bool aberto;
  final num total;
  final List<ItemCarrinho> itens;
}
