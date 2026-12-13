# Schemas oficiais da NF-e usados só nos testes

`PL_010i_v1.02/NFe/` — Pacote de Liberação nº 010i v1.02 (NT 2025.002 v1.60 e NT 2026.011 v1.00), publicado em
07/12/2026 no Portal Nacional da NF-e (Downloads > Esquemas XML), em produção desde 14/12/2026.

Por que existe: a biblioteca `wmixvideo/nfe` (5.1.11 e até a 5.1.15, de 08/12/2026) empacota no máximo o PL_010h, então
`DFXMLValidador` não valida contra o schema em vigor. `NfeDocumentoBuilderTest` valida a `<NFe>` assinada contra estes
arquivos também.

Atualização: a cada novo Pacote de Liberação, baixar o ZIP do portal, trocar a pasta (ou criar `PL_010j_...`) e ajustar
`SCHEMA_OFICIAL` no teste. Arquivos copiados sem alteração.
