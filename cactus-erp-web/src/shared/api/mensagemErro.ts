/**
 * Texto a mostrar ao usuário. Os clientes de `httpClients` já normalizam a falha em `ApiError`, cuja
 * `message` é o `detail` do servidor; não há `error.response` para inspecionar na tela.
 */
export function mensagemErro(erro: unknown, padrao = 'Não foi possível concluir.'): string {
  return erro instanceof Error && erro.message ? erro.message : padrao
}
