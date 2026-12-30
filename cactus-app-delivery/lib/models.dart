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
      vendidos = j['vendidos'] ?? 0,
      variantes = [for (final v in j['variantes'] ?? []) Variante.de(v)];

  final int id;
  final String nome;
  final String? descricao;
  final num? preco;
  final bool disponivel;
  final List<int> imagens;
  final List<Variante> variantes;
  final int vendidos;
}

/// "Borda: Catupiry, Sabores: Calabresa · sem cebola" (vazio sem opções nem observação).
String detalheItem(Map<String, dynamic> j) => [
  [for (final o in j['opcoes'] ?? []) '${o['grupo']}: ${o['nome']}'].join(', '),
  '${j['observacao'] ?? ''}',
].where((t) => t.isNotEmpty).join(' · ');

class Opcao {
  Opcao.de(Map<String, dynamic> j) : id = j['id'], nome = j['nome'] ?? '', preco = j['preco'] ?? 0;

  final int id;
  final String nome;
  final num preco;
}

class GrupoOpcao {
  GrupoOpcao.de(Map<String, dynamic> j)
    : nome = j['nome'] ?? '',
      min = j['minEscolhas'] ?? 0,
      max = j['maxEscolhas'] ?? 1,
      maior = j['regraPreco'] == 'MAIOR',
      opcoes = [
        for (final o in j['opcoes'] ?? [])
          if (o['ativa'] != false) Opcao.de(o),
      ];

  final String nome;
  final int min, max;

  /// Cobra só a opção mais cara do grupo (pizza meio a meio).
  final bool maior;
  final List<Opcao> opcoes;

  Iterable<Opcao> escolhidas(Set<int> ids) => opcoes.where((o) => ids.contains(o.id));

  /// Só para exibir: o preço que vale é recalculado no servidor.
  num acrescimo(Set<int> ids) =>
      escolhidas(ids).fold<num>(0, (s, o) => maior ? (o.preco > s ? o.preco : s) : s + o.preco);

  String get regra {
    final r = min == 0 ? 'Opcional, até $max' : (min == max ? 'Escolha $min' : 'Escolha de $min a $max');
    return maior && max > 1 ? '$r (vale o maior preço)' : r;
  }
}

class Loja {
  Loja.de(Map<String, dynamic> j)
    : id = j['id'],
      aberta = j['aberta'] ?? true,
      pagamentoNaEntrega = j['pagamentoNaEntrega'] ?? false,
      proximaAbertura = j['proximaAbertura'],
      pedidoMinimo = j['entrega']?['pedidoMinimo'] ?? 0,
      tempoEntrega = j['entrega']?['tempoEntregaMin'],
      tempoRetirada = j['entrega']?['tempoRetiradaMin'],
      somenteBairro = (j['entrega']?['somenteBairro'] ?? false) && (j['entrega']?['bairros'] ?? []).isNotEmpty,
      bairros = [for (final b in j['entrega']?['bairros'] ?? []) Bairro.de(b)];

  final int id;
  final bool aberta, pagamentoNaEntrega;
  final String? proximaAbertura;
  final bool somenteBairro;
  final num pedidoMinimo;
  final int? tempoEntrega, tempoRetirada;
  final List<Bairro> bairros;

  /// Quanto falta para o pedido mínimo (0 = atingido).
  num falta(num subtotal) => pedidoMinimo > subtotal ? pedidoMinimo - subtotal : 0;

  /// Minutos estimados da opção de frete escolhida (null = sem estimativa).
  int? tempo(String servico, String bairro) => switch (servico) {
    'RETIRADA_NA_LOJA' => tempoRetirada,
    'ENTREGA_BAIRRO' => bairros.where((b) => b.nome == bairro).firstOrNull?.tempo ?? tempoEntrega,
    _ => null,
  };
}

class Bairro {
  Bairro.de(Map<String, dynamic> j) : nome = j['bairro'] ?? '', taxa = j['taxa'] ?? 0, tempo = j['tempoMinutos'];

  final String nome;
  final num taxa;
  final int? tempo;
}

class ItemCarrinho {
  ItemCarrinho.de(Map<String, dynamic> j)
    : id = j['id'],
      varianteId = j['varianteProdutoLojaId'],
      nome = j['nomeProduto'] ?? '',
      quantidade = j['quantidade'] ?? 0,
      precoUnitario = j['precoUnitario'] ?? 0,
      total = j['valorTotal'] ?? 0,
      detalhe = detalheItem(j);

  final int id, varianteId;
  final String nome, detalhe;
  final num quantidade, precoUnitario, total;
}

class Carrinho {
  Carrinho.de(Map<String, dynamic> j)
    : token = j['token'],
      aberto = j['situacao'] == 'ABERTO',
      total = j['valorTotal'] ?? 0,
      descontoCombos = j['descontoCombos'] ?? 0,
      combos = [for (final n in j['combos'] ?? []) '$n'],
      itens = [for (final i in j['itens'] ?? []) ItemCarrinho.de(i)];

  final String token;
  final bool aberto;
  final num total, descontoCombos;
  final List<String> combos;
  final List<ItemCarrinho> itens;
}
