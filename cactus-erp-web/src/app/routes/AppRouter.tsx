import { lazy, Suspense } from 'react'
import { Spin } from 'antd'
import { createBrowserRouter, Navigate, Outlet, RouterProvider } from 'react-router-dom'
import LoginPage from '@features/auth/LoginPage'
import CallbackPage from '@features/auth/CallbackPage'
import LogoutPage from '@features/auth/LogoutPage'
import SilentRenewPage from '@features/auth/SilentRenewPage'
import DashboardPage from '@features/dashboard/DashboardPage'
import { MODULE_NAV } from '@shared/ui/NavConfig'
import AppLayout from '@app/layout/AppLayout'
import RequireAuth from './RequireAuth'
import RequireAuthority from './RequireAuthority'
import NotFoundPage from './NotFoundPage'

const ClientesListPage = lazy(() => import('@features/clientes/ClientesListPage'))
const ClienteFormPage = lazy(() => import('@features/clientes/ClienteFormPage'))
const FornecedoresListPage = lazy(() => import('@features/fornecedores/FornecedoresListPage'))
const FornecedorFormPage = lazy(() => import('@features/fornecedores/FornecedorFormPage'))
const TransportadorasListPage = lazy(
  () => import('@features/transportadoras/TransportadorasListPage'),
)
const TransportadoraFormPage = lazy(
  () => import('@features/transportadoras/TransportadoraFormPage'),
)
const ColaboradoresListPage = lazy(() => import('@features/colaboradores/ColaboradoresListPage'))
const ColaboradorFormPage = lazy(() => import('@features/colaboradores/ColaboradorFormPage'))
const EmpresasListPage = lazy(() => import('@features/empresas/EmpresasListPage'))
const EmpresaFormPage = lazy(() => import('@features/empresas/EmpresaFormPage'))
const ProdutosListPage = lazy(() => import('@features/produtos/ProdutosListPage'))
const ProdutoFormPage = lazy(() => import('@features/produtos/ProdutoFormPage'))
const TabelasPrecoListPage = lazy(() => import('@features/tabelas-preco/TabelasPrecoListPage'))
const TabelaPrecoFormPage = lazy(() => import('@features/tabelas-preco/TabelaPrecoFormPage'))
const GruposTributariosListPage = lazy(
  () => import('@features/tributacao/GruposTributariosListPage'),
)
const OperacoesFiscaisListPage = lazy(() => import('@features/tributacao/OperacoesFiscaisListPage'))
const ConfiguracoesTributariasListPage = lazy(
  () => import('@features/tributacao/ConfiguracoesTributariasListPage'),
)
const ConfiguracaoTributariaFormPage = lazy(
  () => import('@features/tributacao/ConfiguracaoTributariaFormPage'),
)
const DepositosListPage = lazy(() => import('@features/estoque/DepositosListPage'))
const DepositoFormPage = lazy(() => import('@features/estoque/DepositoFormPage'))
const SaldosListPage = lazy(() => import('@features/estoque/SaldosListPage'))
const MovimentosListPage = lazy(() => import('@features/estoque/MovimentosListPage'))
const TransferenciasListPage = lazy(() => import('@features/estoque/TransferenciasListPage'))
const ConfiguracaoEstoquePage = lazy(() => import('@features/estoque/ConfiguracaoEstoquePage'))
const InventariosListPage = lazy(() => import('@features/estoque/InventariosListPage'))
const InventarioDetailPage = lazy(() => import('@features/estoque/InventarioDetailPage'))
const LotesListPage = lazy(() => import('@features/estoque/LotesListPage'))
const NumerosSerieListPage = lazy(() => import('@features/estoque/NumerosSerieListPage'))
const KitsPage = lazy(() => import('@features/estoque/KitsPage'))
const CurvaAbcPage = lazy(() => import('@features/estoque/CurvaAbcPage'))
const CentralRelatoriosPage = lazy(() => import('@features/estoque/CentralRelatoriosPage'))
const InsightsPage = lazy(() => import('@features/estoque/InsightsPage'))
const ConsumoInternoPage = lazy(() => import('@features/estoque/ConsumoInternoPage'))
const TransformacoesPage = lazy(() => import('@features/estoque/TransformacoesPage'))
const ConsignacoesPage = lazy(() => import('@features/estoque/ConsignacoesPage'))
const PontosReposicaoPage = lazy(() => import('@features/estoque/PontosReposicaoPage'))
const QualidadePage = lazy(() => import('@features/estoque/QualidadePage'))
const FichaMovimentacaoPage = lazy(() => import('@features/estoque/FichaMovimentacaoPage'))
const UsuariosListPage = lazy(() => import('@features/seguranca/UsuariosListPage'))
const UsuarioFormPage = lazy(() => import('@features/seguranca/UsuarioFormPage'))
const PapeisListPage = lazy(() => import('@features/seguranca/PapeisListPage'))
const PapelFormPage = lazy(() => import('@features/seguranca/PapelFormPage'))
const FuncionalidadesListPage = lazy(() => import('@features/seguranca/FuncionalidadesListPage'))
const ModulosListPage = lazy(() => import('@features/seguranca/ModulosListPage'))
const DocumentosListPage = lazy(() => import('@features/ged/DocumentosListPage'))
const DocumentoUploadPage = lazy(() => import('@features/ged/DocumentoUploadPage'))
const DocumentoDetailPage = lazy(() => import('@features/ged/DocumentoDetailPage'))
const PastasListPage = lazy(() => import('@features/ged/PastasListPage'))
const TiposDocumentoListPage = lazy(() => import('@features/ged/TiposDocumentoListPage'))
const SugestaoCompraPage = lazy(() => import('@features/compras/SugestaoCompraPage'))
const RequisicoesListPage = lazy(() => import('@features/compras/RequisicoesListPage'))
const RequisicaoFormPage = lazy(() => import('@features/compras/RequisicaoFormPage'))
const RequisicaoDetailPage = lazy(() => import('@features/compras/RequisicaoDetailPage'))
const CotacaoFornecedorPage = lazy(() => import('@features/compras/CotacaoFornecedorPage'))
const CotacaoDetailPage = lazy(() => import('@features/compras/CotacaoDetailPage'))
const PedidosListPage = lazy(() => import('@features/compras/PedidosListPage'))
const PedidoFormPage = lazy(() => import('@features/compras/PedidoFormPage'))
const PedidoDetailPage = lazy(() => import('@features/compras/PedidoDetailPage'))
const ImportacoesNfeListPage = lazy(() => import('@features/compras/ImportacoesNfeListPage'))
const ImportacaoNfeDetailPage = lazy(() => import('@features/compras/ImportacaoNfeDetailPage'))
const ConfiguracaoComprasPage = lazy(() => import('@features/compras/ConfiguracaoComprasPage'))
const RelatorioPedidosCompraPage = lazy(
  () => import('@features/compras/RelatorioPedidosCompraPage'),
)
const IndicadoresEstoquePage = lazy(() => import('@features/bi/IndicadoresEstoquePage'))
const EstoqueValorPage = lazy(() => import('@features/bi/EstoqueValorPage'))
const CurvaAbcIndicadorPage = lazy(() => import('@features/bi/CurvaAbcIndicadorPage'))
const ComprasFornecedorPage = lazy(() => import('@features/bi/ComprasFornecedorPage'))
const FaturamentoDimensaoPage = lazy(() => import('@features/bi/FaturamentoDimensaoPage'))
const EtlExecucaoPage = lazy(() => import('@features/bi/EtlExecucaoPage'))
const FaturamentoPage = lazy(() => import('@features/bi/FaturamentoPage'))
const MaisVendidosPage = lazy(() => import('@features/bi/MaisVendidosPage'))
const ProducaoIndicadoresPage = lazy(() => import('@features/bi/ProducaoIndicadoresPage'))
const VendedoresListPage = lazy(() => import('@features/vendas/VendedoresListPage'))
const VendedorFormPage = lazy(() => import('@features/vendas/VendedorFormPage'))
const ComissaoPerfisListPage = lazy(() => import('@features/vendas/ComissaoPerfisListPage'))
const ComissaoPerfilFormPage = lazy(() => import('@features/vendas/ComissaoPerfilFormPage'))
const CondicoesPagamentoListPage = lazy(() => import('@features/vendas/CondicoesPagamentoListPage'))
const CondicaoPagamentoFormPage = lazy(() => import('@features/vendas/CondicaoPagamentoFormPage'))
const NotasFiscaisTiposPage = lazy(() => import('@features/vendas/NotasFiscaisTiposPage'))
const OrcamentosListPage = lazy(() => import('@features/vendas/OrcamentosListPage'))
const OrcamentoFormPage = lazy(() => import('@features/vendas/OrcamentoFormPage'))
const OrcamentoDetailPage = lazy(() => import('@features/vendas/OrcamentoDetailPage'))
const VendasListPage = lazy(() => import('@features/vendas/VendasListPage'))
const RelatoriosVendasPage = lazy(() => import('@features/vendas/RelatoriosVendasPage'))
const VendaFormPage = lazy(() => import('@features/vendas/VendaFormPage'))
const VendaDetailPage = lazy(() => import('@features/vendas/VendaDetailPage'))
const ComissoesListPage = lazy(() => import('@features/vendas/ComissoesListPage'))
const VendasPdvListPage = lazy(() => import('@features/vendas/VendasPdvListPage'))
const NotasFiscaisListPage = lazy(() => import('@features/fiscal/NotasFiscaisListPage'))
const NotaFiscalDetailPage = lazy(() => import('@features/fiscal/NotaFiscalDetailPage'))
const InutilizacoesNfeListPage = lazy(() => import('@features/fiscal/InutilizacoesNfeListPage'))
const DfeDocumentosListPage = lazy(() => import('@features/fiscal/DfeDocumentosListPage'))
const CtesListPage = lazy(() => import('@features/fiscal/CtesListPage'))
const CteDetailPage = lazy(() => import('@features/fiscal/CteDetailPage'))
const MdfesListPage = lazy(() => import('@features/fiscal/MdfesListPage'))
const MdfeDetailPage = lazy(() => import('@features/fiscal/MdfeDetailPage'))
const NotasServicoListPage = lazy(() => import('@features/fiscal/NotasServicoListPage'))
const NotaServicoDetailPage = lazy(() => import('@features/fiscal/NotaServicoDetailPage'))
const ListasServicoMunicipalListPage = lazy(
  () => import('@features/fiscal/ListasServicoMunicipalListPage'),
)
const ContadorPage = lazy(() => import('@features/fiscal/ContadorPage'))
const NotasPeriodoPage = lazy(() => import('@features/fiscal/NotasPeriodoPage'))
const OsAberturasListPage = lazy(() => import('@features/os/OsAberturasListPage'))
const OsAberturaFormPage = lazy(() => import('@features/os/OsAberturaFormPage'))
const OsAberturaDetailPage = lazy(() => import('@features/os/OsAberturaDetailPage'))
const OsStatusListPage = lazy(() => import('@features/os/OsStatusListPage'))
const OsContratosPage = lazy(() => import('@features/os/OsContratosPage'))
const OsEquipamentosListPage = lazy(() => import('@features/os/OsEquipamentosListPage'))
const RelatorioOsPeriodoPage = lazy(() => import('@features/os/RelatorioOsPeriodoPage'))
const PrevisaoFunilPage = lazy(() => import('@features/crm/PrevisaoFunilPage'))
const OportunidadesKanbanPage = lazy(() => import('@features/crm/OportunidadesKanbanPage'))
const AgendaAtividadesPage = lazy(() => import('@features/crm/AgendaAtividadesPage'))
const OportunidadesListPage = lazy(() => import('@features/crm/OportunidadesListPage'))
const OportunidadeFormPage = lazy(() => import('@features/crm/OportunidadeFormPage'))
const LeadsListPage = lazy(() => import('@features/crm/LeadsListPage'))
const LeadFormPage = lazy(() => import('@features/crm/LeadFormPage'))
const EstagiosFunilListPage = lazy(() => import('@features/crm/EstagiosFunilListPage'))
const ContasReceberListPage = lazy(() => import('@features/financeiro/ContasReceberListPage'))
const ContaReceberFormPage = lazy(() => import('@features/financeiro/ContaReceberFormPage'))
const ContaReceberDetailPage = lazy(() => import('@features/financeiro/ContaReceberDetailPage'))
const TitulosRecorrentesPage = lazy(() => import('@features/financeiro/TitulosRecorrentesPage'))
const ContasPagarListPage = lazy(() => import('@features/financeiro/ContasPagarListPage'))
const ContaPagarFormPage = lazy(() => import('@features/financeiro/ContaPagarFormPage'))
const ContaPagarDetailPage = lazy(() => import('@features/financeiro/ContaPagarDetailPage'))
const NaturezasFinanceirasListPage = lazy(
  () => import('@features/financeiro/NaturezasFinanceirasListPage'),
)
const TiposDocumentoFinanceiroListPage = lazy(
  () => import('@features/financeiro/TiposDocumentoFinanceiroListPage'),
)
const ConfiguracaoFinanceiroPage = lazy(
  () => import('@features/financeiro/ConfiguracaoFinanceiroPage'),
)
const ContasBancariasListPage = lazy(() => import('@features/financeiro/ContasBancariasListPage'))
const ContaBancariaFormPage = lazy(() => import('@features/financeiro/ContaBancariaFormPage'))
const MovimentosCaixaBancoListPage = lazy(
  () => import('@features/financeiro/MovimentosCaixaBancoListPage'),
)
const ChequesEmitidosListPage = lazy(() => import('@features/financeiro/ChequesEmitidosListPage'))
const ChequesRecebidosListPage = lazy(() => import('@features/financeiro/ChequesRecebidosListPage'))
const TransferenciasBancariasListPage = lazy(
  () => import('@features/financeiro/TransferenciasBancariasListPage'),
)
const AplicacoesFinanceirasListPage = lazy(
  () => import('@features/financeiro/AplicacoesFinanceirasListPage'),
)
const PosicaoCaixaPage = lazy(() => import('@features/financeiro/PosicaoCaixaPage'))
const FluxoCaixaPage = lazy(() => import('@features/financeiro/FluxoCaixaPage'))
const CobrancaPage = lazy(() => import('@features/financeiro/CobrancaPage'))
const TitulosEmAbertoPage = lazy(() => import('@features/financeiro/TitulosEmAbertoPage'))
const ConciliacaoBancariaPage = lazy(() => import('@features/financeiro/ConciliacaoBancariaPage'))
const EdiBancarioPage = lazy(() => import('@features/financeiro/EdiBancarioPage'))
const RecebiveisCartaoListPage = lazy(() => import('@features/financeiro/RecebiveisCartaoListPage'))
const TaxasAdquirenciaListPage = lazy(() => import('@features/financeiro/TaxasAdquirenciaListPage'))
const PlanoContasListPage = lazy(() => import('@features/contabilidade/PlanoContasListPage'))
const RegrasContabilizacaoListPage = lazy(
  () => import('@features/contabilidade/RegrasContabilizacaoListPage'),
)
const EnviosContabeisPage = lazy(() => import('@features/contabilidade/EnviosContabeisPage'))
const PendenciasContabilizacaoPage = lazy(
  () => import('@features/contabilidade/PendenciasContabilizacaoPage'),
)
const CentrosCustoListPage = lazy(() => import('@features/contabilidade/CentrosCustoListPage'))
const LancamentosListPage = lazy(() => import('@features/contabilidade/LancamentosListPage'))
const LancamentoFormPage = lazy(() => import('@features/contabilidade/LancamentoFormPage'))
const LancamentoDetailPage = lazy(() => import('@features/contabilidade/LancamentoDetailPage'))
const BalancetePage = lazy(() => import('@features/contabilidade/BalancetePage'))
const OrcamentoPage = lazy(() => import('@features/contabilidade/OrcamentoPage'))
const DrePage = lazy(() => import('@features/contabilidade/DrePage'))
const RazaoPage = lazy(() => import('@features/contabilidade/RazaoPage'))
const LojasListPage = lazy(() => import('@features/loja-virtual/LojasListPage'))
const CategoriasListPage = lazy(() => import('@features/loja-virtual/CategoriasListPage'))
const AtributosCategoriaListPage = lazy(
  () => import('@features/loja-virtual/AtributosCategoriaListPage'),
)
const ProdutosListPage2 = lazy(() => import('@features/loja-virtual/ProdutosListPage'))
const ProdutoLojaFormPage = lazy(() => import('@features/loja-virtual/ProdutoLojaFormPage'))
const CuponsListPage = lazy(() => import('@features/loja-virtual/CuponsListPage'))
const MensalidadesListPage = lazy(() => import('@features/loja-virtual/MensalidadesListPage'))
const MobilePage = lazy(() => import('@features/mobile/MobilePage'))
const DevolucoesListPage = lazy(() => import('@features/loja-virtual/DevolucoesListPage'))
const VisaoGeralLojaPage = lazy(() => import('@features/loja-virtual/painel/VisaoGeralLojaPage'))
const EntregadoresPage = lazy(() => import('@features/loja-virtual/painel/EntregadoresPage'))
const EntregadorPage = lazy(() => import('@features/entregador/EntregadorPage'))
const PedidosQuadroPage = lazy(() => import('@features/loja-virtual/painel/PedidosQuadroPage'))
const BannersPage = lazy(() => import('@features/loja-virtual/painel/BannersPage'))
const CampanhasPushPage = lazy(() => import('@features/loja-virtual/painel/CampanhasPushPage'))
const FidelidadePage = lazy(() => import('@features/loja-virtual/painel/FidelidadePage'))
const MarcaLojaPage = lazy(() => import('@features/loja-virtual/painel/MarcaLojaPage'))
const AnalyticsLojaPage = lazy(() => import('@features/loja-virtual/AnalyticsLojaPage'))
const TemaEditorPage = lazy(() => import('@features/loja-virtual/admin/TemaEditorPage'))
const ConteudoLojaPage = lazy(() => import('@features/loja-virtual/admin/ConteudoLojaPage'))
const PromocoesLojaPage = lazy(() => import('@features/loja-virtual/admin/PromocoesLojaPage'))
const FreteLojaPage = lazy(() => import('@features/loja-virtual/admin/FreteLojaPage'))
const PagamentosLojaPage = lazy(() => import('@features/loja-virtual/admin/PagamentosLojaPage'))
const ClientesLojaAdminPage = lazy(() =>
  import('@features/loja-virtual/admin/ListasOperacionaisPages').then((m) => ({
    default: m.ClientesLojaAdminPage,
  })),
)
const CarrinhosAbandonadosPage = lazy(() =>
  import('@features/loja-virtual/admin/ListasOperacionaisPages').then((m) => ({
    default: m.CarrinhosAbandonadosPage,
  })),
)
const EstoqueLojaPage = lazy(() =>
  import('@features/loja-virtual/admin/ListasOperacionaisPages').then((m) => ({
    default: m.EstoqueLojaPage,
  })),
)
const ConfiguracoesLojaPage = lazy(
  () => import('@features/loja-virtual/admin/ConfiguracoesLojaPage'),
)
const EquipeLojaPage = lazy(() => import('@features/loja-virtual/admin/EquipeLojaPage'))
const AvaliacoesListPage = lazy(() => import('@features/loja-virtual/AvaliacoesListPage'))
const PedidosListPage2 = lazy(() => import('@features/loja-virtual/PedidosListPage'))
const PedidoLojaDetailPage = lazy(() => import('@features/loja-virtual/PedidoDetailPage'))
const FichasListPage = lazy(() => import('@features/producao/FichasListPage'))
const FichaFormPage = lazy(() => import('@features/producao/FichaFormPage'))
const FichaDetailPage = lazy(() => import('@features/producao/FichaDetailPage'))
const PerfisPrecoPage = lazy(() => import('@features/producao/PerfisPrecoPage'))
const CentrosTrabalhoPage = lazy(() => import('@features/producao/CentrosTrabalhoPage'))
const MrpPage = lazy(() => import('@features/producao/MrpPage'))
const TerceirosPage = lazy(() => import('@features/producao/TerceirosPage'))
const BlocoKPage = lazy(() => import('@features/producao/BlocoKPage'))
const PainelProducaoPage = lazy(() => import('@features/producao/PainelProducaoPage'))
const OrdensListPage = lazy(() => import('@features/producao/OrdensListPage'))
const OrdemDetailPage = lazy(() => import('@features/producao/OrdemDetailPage'))
const ConciliacaoAssistidaPage = lazy(() => import('@features/agentes/ConciliacaoAssistidaPage'))
const PrecoMargemPage = lazy(() => import('@features/agentes/PrecoMargemPage'))
const QualidadeCadastroPage = lazy(() => import('@features/agentes/QualidadeCadastroPage'))
const CredenciaisIaPage = lazy(() => import('@features/agentes/CredenciaisIaPage'))
const CentralAgentesPage = lazy(() => import('@features/agentes/CentralAgentesPage'))
const PainelSincronizacaoPage = lazy(
  () => import('@features/sincronizacao/PainelSincronizacaoPage'),
)
const IncidentesPdvListPage = lazy(() => import('@features/sincronizacao/IncidentesPdvListPage'))
const IntervencoesPdvListPage = lazy(
  () => import('@features/sincronizacao/IntervencoesPdvListPage'),
)
const RegistrosSincronizacaoListPage = lazy(
  () => import('@features/sincronizacao/RegistrosSincronizacaoListPage'),
)
const LotesSincronizacaoListPage = lazy(
  () => import('@features/sincronizacao/LotesSincronizacaoListPage'),
)
const ClientesLojaListPage = lazy(() => import('@features/sincronizacao/ClientesLojaListPage'))

const cadastroBaseNav = MODULE_NAV.find((entry) => entry.key === 'cadastro-base')
if (!cadastroBaseNav) {
  throw new Error(
    "NavConfig sem entrada 'cadastro-base' — AppRouter depende dela pra montar as rotas de Clientes.",
  )
}

const estoqueNav = MODULE_NAV.find((entry) => entry.key === 'estoque')
if (!estoqueNav) {
  throw new Error(
    "NavConfig sem entrada 'estoque' — AppRouter depende dela pra montar as rotas de Depósitos.",
  )
}

const segurancaNav = MODULE_NAV.find((entry) => entry.key === 'seguranca')
if (!segurancaNav) {
  throw new Error(
    "NavConfig sem entrada 'seguranca' — AppRouter depende dela pra montar as rotas de Usuários.",
  )
}

const gedNav = MODULE_NAV.find((entry) => entry.key === 'ged')
if (!gedNav) {
  throw new Error(
    "NavConfig sem entrada 'ged' — AppRouter depende dela pra montar as rotas de Documentos.",
  )
}

const comprasNav = MODULE_NAV.find((entry) => entry.key === 'compras')
if (!comprasNav) {
  throw new Error(
    "NavConfig sem entrada 'compras' — AppRouter depende dela pra montar as rotas de Requisições/Pedidos.",
  )
}

const biNav = MODULE_NAV.find((entry) => entry.key === 'bi')
if (!biNav) {
  throw new Error(
    "NavConfig sem entrada 'bi' — AppRouter depende dela pra montar as rotas de indicadores.",
  )
}

const vendasNav = MODULE_NAV.find((entry) => entry.key === 'vendas')
if (!vendasNav) {
  throw new Error(
    "NavConfig sem entrada 'vendas' — AppRouter depende dela pra montar as rotas de Orçamentos/Vendas.",
  )
}

const fiscalNav = MODULE_NAV.find((entry) => entry.key === 'fiscal')
if (!fiscalNav) {
  throw new Error(
    "NavConfig sem entrada 'fiscal' — AppRouter depende dela pra montar as rotas de Notas Fiscais/CT-e.",
  )
}

const osNav = MODULE_NAV.find((entry) => entry.key === 'os')
if (!osNav) {
  throw new Error(
    "NavConfig sem entrada 'os' — AppRouter depende dela pra montar as rotas de Ordem de Serviço.",
  )
}

const crmNav = MODULE_NAV.find((entry) => entry.key === 'crm')
if (!crmNav) {
  throw new Error(
    "NavConfig sem entrada 'crm' — AppRouter depende dela pra montar as rotas de Leads/Oportunidades.",
  )
}

const financeiroNav = MODULE_NAV.find((entry) => entry.key === 'financeiro')
if (!financeiroNav) {
  throw new Error(
    "NavConfig sem entrada 'financeiro' — AppRouter depende dela pra montar as rotas de Contas a Receber/Pagar.",
  )
}

const contabilidadeNav = MODULE_NAV.find((entry) => entry.key === 'contabilidade')
if (!contabilidadeNav) {
  throw new Error(
    "NavConfig sem entrada 'contabilidade' — AppRouter depende dela pra montar as rotas de Plano de Contas/Lançamentos.",
  )
}

const sincronizacaoNav = MODULE_NAV.find((entry) => entry.key === 'sincronizacao')
if (!sincronizacaoNav) {
  throw new Error(
    "NavConfig sem entrada 'sincronizacao' — AppRouter depende dela pra montar as rotas de Registros/Lotes/Clientes de Loja.",
  )
}

const agentesNav = MODULE_NAV.find((entry) => entry.key === 'agentes')
if (!agentesNav) {
  throw new Error(
    "NavConfig sem entrada 'agentes' — AppRouter depende dela pra montar a Central de Agentes.",
  )
}

const producaoNav = MODULE_NAV.find((entry) => entry.key === 'producao')
if (!producaoNav) {
  throw new Error(
    "NavConfig sem entrada 'producao' — AppRouter depende dela pra montar a Produção.",
  )
}

const lojaVirtualNav = MODULE_NAV.find((entry) => entry.key === 'loja-virtual')
if (!lojaVirtualNav) {
  throw new Error(
    "NavConfig sem entrada 'loja-virtual' — AppRouter depende dela pra montar as rotas de Lojas/Categorias/Produtos/Pedidos.",
  )
}

const router = createBrowserRouter([
  { path: '/login', element: <LoginPage /> },
  { path: '/callback', element: <CallbackPage /> },
  { path: '/logout', element: <LogoutPage /> },
  { path: '/silent-renew', element: <SilentRenewPage /> },
  // Resposta de cotação pelo fornecedor: sem login, a credencial é o token do link.
  {
    path: '/cotacao-fornecedor/:token',
    element: (
      <Suspense fallback={<Spin style={{ display: 'block', marginTop: 48 }} />}>
        <CotacaoFornecedorPage />
      </Suspense>
    ),
  },
  // Página do entregador: sem login, a credencial é o token do link.
  {
    path: '/entregador/:token',
    element: (
      <Suspense fallback={<Spin style={{ display: 'block', marginTop: 48 }} />}>
        <EntregadorPage />
      </Suspense>
    ),
  },
  {
    path: '/m',
    element: (
      <RequireAuth>
        <Suspense fallback={<Spin style={{ display: 'block', marginTop: 48 }} />}>
          <MobilePage />
        </Suspense>
      </RequireAuth>
    ),
  },
  {
    path: '/',
    element: (
      <RequireAuth>
        <AppLayout />
      </RequireAuth>
    ),
    children: [
      { index: true, element: <DashboardPage /> },
      {
        path: cadastroBaseNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={cadastroBaseNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          // Todos os 6 sub-cadastros (Clientes/Fornecedores/Colaboradores/
          // Empresas/Produtos/Tabelas de Preço) já têm tela — este index é só
          // um redirect de conveniência, não uma landing própria do módulo.
          { index: true, element: <Navigate to="clientes" replace /> },
          { path: 'clientes', element: <ClientesListPage /> },
          { path: 'clientes/novo', element: <ClienteFormPage /> },
          { path: 'clientes/:id', element: <ClienteFormPage /> },
          { path: 'fornecedores', element: <FornecedoresListPage /> },
          { path: 'fornecedores/novo', element: <FornecedorFormPage /> },
          { path: 'fornecedores/:id', element: <FornecedorFormPage /> },
          { path: 'transportadoras', element: <TransportadorasListPage /> },
          { path: 'transportadoras/novo', element: <TransportadoraFormPage /> },
          { path: 'transportadoras/:id', element: <TransportadoraFormPage /> },
          { path: 'colaboradores', element: <ColaboradoresListPage /> },
          { path: 'colaboradores/novo', element: <ColaboradorFormPage /> },
          { path: 'colaboradores/:id', element: <ColaboradorFormPage /> },
          { path: 'empresas', element: <EmpresasListPage /> },
          { path: 'empresas/novo', element: <EmpresaFormPage /> },
          { path: 'empresas/:id', element: <EmpresaFormPage /> },
          { path: 'produtos', element: <ProdutosListPage /> },
          { path: 'produtos/novo', element: <ProdutoFormPage /> },
          { path: 'produtos/:id', element: <ProdutoFormPage /> },
          { path: 'qualidade', element: <QualidadeCadastroPage /> },
          { path: 'tabelas-preco', element: <TabelasPrecoListPage /> },
          { path: 'tabelas-preco/novo', element: <TabelaPrecoFormPage /> },
          { path: 'tabelas-preco/:id', element: <TabelaPrecoFormPage /> },
          { path: 'grupos-tributarios', element: <GruposTributariosListPage /> },
          { path: 'operacoes-fiscais', element: <OperacoesFiscaisListPage /> },
          { path: 'configuracoes-tributarias', element: <ConfiguracoesTributariasListPage /> },
          { path: 'configuracoes-tributarias/novo', element: <ConfiguracaoTributariaFormPage /> },
          { path: 'configuracoes-tributarias/:id', element: <ConfiguracaoTributariaFormPage /> },
        ],
      },
      {
        path: estoqueNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={estoqueNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          // Fase A (2026-09-02): Depósitos/Saldos/Movimentos/Transferências/
          // Configuração. Fase B (2026-09-02): Inventário Físico/Lote/Número
          // de Série/Kit/Curva ABC.
          { index: true, element: <Navigate to="depositos" replace /> },
          { path: 'depositos', element: <DepositosListPage /> },
          { path: 'depositos/novo', element: <DepositoFormPage /> },
          { path: 'depositos/:id', element: <DepositoFormPage /> },
          { path: 'saldos', element: <SaldosListPage /> },
          { path: 'movimentos', element: <MovimentosListPage /> },
          { path: 'transferencias', element: <TransferenciasListPage /> },
          { path: 'inventarios', element: <InventariosListPage /> },
          { path: 'inventarios/:id', element: <InventarioDetailPage /> },
          { path: 'lotes', element: <LotesListPage /> },
          { path: 'numeros-serie', element: <NumerosSerieListPage /> },
          { path: 'kits', element: <KitsPage /> },
          { path: 'ficha-movimentacao', element: <FichaMovimentacaoPage /> },
          { path: 'curva-abc', element: <CurvaAbcPage /> },
          { path: 'relatorios', element: <CentralRelatoriosPage /> },
          { path: 'reposicao', element: <InsightsPage /> },
          { path: 'pontos-reposicao', element: <PontosReposicaoPage /> },
          { path: 'transformacoes', element: <TransformacoesPage /> },
          { path: 'consumo-interno', element: <ConsumoInternoPage /> },
          { path: 'consignacoes', element: <ConsignacoesPage /> },
          { path: 'qualidade', element: <QualidadePage /> },
          { path: 'preco-margem', element: <PrecoMargemPage /> },
          { path: 'configuracao', element: <ConfiguracaoEstoquePage /> },
        ],
      },
      {
        path: segurancaNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={segurancaNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="usuarios" replace /> },
          { path: 'usuarios', element: <UsuariosListPage /> },
          { path: 'usuarios/novo', element: <UsuarioFormPage /> },
          { path: 'usuarios/:id', element: <UsuarioFormPage /> },
          { path: 'papeis', element: <PapeisListPage /> },
          { path: 'papeis/novo', element: <PapelFormPage /> },
          { path: 'papeis/:id', element: <PapelFormPage /> },
          { path: 'funcionalidades', element: <FuncionalidadesListPage /> },
          { path: 'modulos', element: <ModulosListPage /> },
        ],
      },
      {
        path: gedNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={gedNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="documentos" replace /> },
          { path: 'documentos', element: <DocumentosListPage /> },
          { path: 'documentos/novo', element: <DocumentoUploadPage /> },
          { path: 'documentos/:id', element: <DocumentoDetailPage /> },
          { path: 'pastas', element: <PastasListPage /> },
          { path: 'tipos-documento', element: <TiposDocumentoListPage /> },
        ],
      },
      {
        path: comprasNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={comprasNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          // Cotações e Recebimentos não têm listagem própria no menu — só
          // existem no contexto de uma Requisição/Pedido pai (mesmo padrão de
          // Transferências/Inventários no Estoque), então só ganham rota de
          // detalhe aqui, sem entrada em `compras-*` do NavConfig.
          { index: true, element: <Navigate to="requisicoes" replace /> },
          { path: 'sugestao', element: <SugestaoCompraPage /> },
          { path: 'requisicoes', element: <RequisicoesListPage /> },
          { path: 'requisicoes/novo', element: <RequisicaoFormPage /> },
          { path: 'requisicoes/:id', element: <RequisicaoDetailPage /> },
          { path: 'cotacoes/:id', element: <CotacaoDetailPage /> },
          { path: 'entradas-nfe', element: <ImportacoesNfeListPage /> },
          { path: 'entradas-nfe/:id', element: <ImportacaoNfeDetailPage /> },
          { path: 'pedidos', element: <PedidosListPage /> },
          { path: 'pedidos/novo', element: <PedidoFormPage /> },
          { path: 'pedidos/:id', element: <PedidoDetailPage /> },
          { path: 'relatorios', element: <RelatorioPedidosCompraPage /> },
          { path: 'configuracao', element: <ConfiguracaoComprasPage /> },
        ],
      },
      {
        path: biNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={biNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="estoque-valor" replace /> },
          { path: 'estoque-valor', element: <EstoqueValorPage /> },
          { path: 'curva-abc', element: <CurvaAbcIndicadorPage /> },
          { path: 'indicadores-estoque', element: <IndicadoresEstoquePage /> },
          { path: 'compras-fornecedor', element: <ComprasFornecedorPage /> },
          { path: 'faturamento', element: <FaturamentoPage /> },
          { path: 'mais-vendidos', element: <MaisVendidosPage /> },
          { path: 'producao', element: <ProducaoIndicadoresPage /> },
          { path: 'faturamento-dimensao', element: <FaturamentoDimensaoPage /> },
          { path: 'etl', element: <EtlExecucaoPage /> },
        ],
      },
      {
        path: vendasNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={vendasNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          // Fase A (2026-09-05): Vendedores/Perfis de Comissão, Condições de
          // Pagamento, Notas Fiscais (Tipo/Modelo), Orçamento→Venda→Frete/
          // Comissão. Fase B (registrada no BACKLOG, não construída ainda):
          // AFV (VendedorRota/VendedorMeta), ComissaoObjetivo.
          { index: true, element: <Navigate to="orcamentos" replace /> },
          { path: 'orcamentos', element: <OrcamentosListPage /> },
          { path: 'orcamentos/novo', element: <OrcamentoFormPage /> },
          { path: 'orcamentos/:id', element: <OrcamentoDetailPage /> },
          { path: 'vendas', element: <VendasListPage /> },
          { path: 'vendas/novo', element: <VendaFormPage /> },
          { path: 'vendas/:id', element: <VendaDetailPage /> },
          { path: 'vendedores', element: <VendedoresListPage /> },
          { path: 'vendedores/novo', element: <VendedorFormPage /> },
          { path: 'vendedores/:id', element: <VendedorFormPage /> },
          { path: 'comissao-perfis', element: <ComissaoPerfisListPage /> },
          { path: 'comissao-perfis/novo', element: <ComissaoPerfilFormPage /> },
          { path: 'comissao-perfis/:id', element: <ComissaoPerfilFormPage /> },
          { path: 'condicoes-pagamento', element: <CondicoesPagamentoListPage /> },
          { path: 'condicoes-pagamento/novo', element: <CondicaoPagamentoFormPage /> },
          { path: 'condicoes-pagamento/:id', element: <CondicaoPagamentoFormPage /> },
          { path: 'notas-fiscais-tipos', element: <NotasFiscaisTiposPage /> },
          { path: 'relatorios', element: <RelatoriosVendasPage /> },
          { path: 'comissoes', element: <ComissoesListPage /> },
          { path: 'vendas-pdv', element: <VendasPdvListPage /> },
        ],
      },
      {
        path: fiscalNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={fiscalNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          // NF-e/CT-e nascem a partir de uma Venda `CONFIRMADA` (botões na
          // `VendaDetailPage`, `features/vendas`) — sem form de criação aqui.
          { index: true, element: <Navigate to="notas-fiscais" replace /> },
          { path: 'notas-fiscais', element: <NotasFiscaisListPage /> },
          { path: 'notas-fiscais/:id', element: <NotaFiscalDetailPage /> },
          { path: 'inutilizacoes-nfe', element: <InutilizacoesNfeListPage /> },
          { path: 'dfe', element: <DfeDocumentosListPage /> },
          { path: 'ctes', element: <CtesListPage /> },
          { path: 'ctes/:id', element: <CteDetailPage /> },
          { path: 'mdfes', element: <MdfesListPage /> },
          { path: 'mdfes/:id', element: <MdfeDetailPage /> },
          { path: 'notas-servico', element: <NotasServicoListPage /> },
          { path: 'notas-servico/:id', element: <NotaServicoDetailPage /> },
          { path: 'listas-servico', element: <ListasServicoMunicipalListPage /> },
          { path: 'notas-periodo', element: <NotasPeriodoPage /> },
          { path: 'contador', element: <ContadorPage /> },
        ],
      },
      {
        path: osNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={osNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="aberturas" replace /> },
          { path: 'aberturas', element: <OsAberturasListPage /> },
          { path: 'aberturas/novo', element: <OsAberturaFormPage /> },
          { path: 'aberturas/:id', element: <OsAberturaDetailPage /> },
          { path: 'status', element: <OsStatusListPage /> },
          { path: 'contratos', element: <OsContratosPage /> },
          { path: 'equipamentos', element: <OsEquipamentosListPage /> },
          { path: 'relatorios', element: <RelatorioOsPeriodoPage /> },
        ],
      },
      {
        path: crmNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={crmNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="funil" replace /> },
          { path: 'funil', element: <OportunidadesKanbanPage /> },
          { path: 'previsao', element: <PrevisaoFunilPage /> },
          { path: 'atividades', element: <AgendaAtividadesPage /> },
          { path: 'oportunidades', element: <OportunidadesListPage /> },
          { path: 'oportunidades/novo', element: <OportunidadeFormPage /> },
          { path: 'oportunidades/:id', element: <OportunidadeFormPage /> },
          { path: 'leads', element: <LeadsListPage /> },
          { path: 'leads/novo', element: <LeadFormPage /> },
          { path: 'leads/:id', element: <LeadFormPage /> },
          { path: 'estagios-funil', element: <EstagiosFunilListPage /> },
        ],
      },
      {
        path: financeiroNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={financeiroNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          // Fase A (2026-09-07): Contas a Receber/Pagar + catálogos (Natureza/Tipo de
          // Documento) + Configuração Financeira. Fase B (2026-09-07): Caixa e Bancos/
          // Cheques/Tesouraria/Fluxo de Caixa/Conciliação Bancária/EDI Bancário.
          { index: true, element: <Navigate to="contas-receber" replace /> },
          { path: 'contas-receber', element: <ContasReceberListPage /> },
          { path: 'contas-receber/novo', element: <ContaReceberFormPage /> },
          { path: 'contas-receber/:id', element: <ContaReceberDetailPage /> },
          { path: 'contas-pagar', element: <ContasPagarListPage /> },
          { path: 'recorrentes', element: <TitulosRecorrentesPage /> },
          { path: 'contas-pagar/novo', element: <ContaPagarFormPage /> },
          { path: 'contas-pagar/:id', element: <ContaPagarDetailPage /> },
          { path: 'naturezas-financeiras', element: <NaturezasFinanceirasListPage /> },
          { path: 'tipos-documento', element: <TiposDocumentoFinanceiroListPage /> },
          { path: 'configuracao', element: <ConfiguracaoFinanceiroPage /> },
          { path: 'contas-bancarias', element: <ContasBancariasListPage /> },
          { path: 'contas-bancarias/novo', element: <ContaBancariaFormPage /> },
          { path: 'contas-bancarias/:id', element: <ContaBancariaFormPage /> },
          { path: 'movimentos', element: <MovimentosCaixaBancoListPage /> },
          { path: 'cheques-emitidos', element: <ChequesEmitidosListPage /> },
          { path: 'cheques-recebidos', element: <ChequesRecebidosListPage /> },
          { path: 'transferencias', element: <TransferenciasBancariasListPage /> },
          { path: 'aplicacoes', element: <AplicacoesFinanceirasListPage /> },
          { path: 'posicao-caixa', element: <PosicaoCaixaPage /> },
          { path: 'fluxo-caixa', element: <FluxoCaixaPage /> },
          { path: 'titulos-em-aberto', element: <TitulosEmAbertoPage /> },
          { path: 'cobranca', element: <CobrancaPage /> },
          { path: 'conciliacao-bancaria', element: <ConciliacaoBancariaPage /> },
          { path: 'conciliacao-assistida', element: <ConciliacaoAssistidaPage /> },
          { path: 'edi-bancario', element: <EdiBancarioPage /> },
          { path: 'recebiveis-cartao', element: <RecebiveisCartaoListPage /> },
          { path: 'taxas-adquirencia', element: <TaxasAdquirenciaListPage /> },
        ],
      },
      {
        path: contabilidadeNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={contabilidadeNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="plano-contas" replace /> },
          { path: 'plano-contas', element: <PlanoContasListPage /> },
          { path: 'centros-custo', element: <CentrosCustoListPage /> },
          { path: 'regras', element: <RegrasContabilizacaoListPage /> },
          { path: 'pendencias', element: <PendenciasContabilizacaoPage /> },
          { path: 'envios', element: <EnviosContabeisPage /> },
          { path: 'lancamentos', element: <LancamentosListPage /> },
          { path: 'lancamentos/novo', element: <LancamentoFormPage /> },
          { path: 'lancamentos/:id', element: <LancamentoDetailPage /> },
          { path: 'balancete', element: <BalancetePage /> },
          { path: 'razao', element: <RazaoPage /> },
          { path: 'dre', element: <DrePage /> },
          { path: 'orcamento', element: <OrcamentoPage /> },
        ],
      },
      {
        path: lojaVirtualNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={lojaVirtualNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="visao-geral" replace /> },
          { path: 'visao-geral', element: <VisaoGeralLojaPage /> },
          { path: 'banners', element: <BannersPage /> },
          { path: 'campanhas-app', element: <CampanhasPushPage /> },
          { path: 'fidelidade', element: <FidelidadePage /> },
          { path: 'marca', element: <MarcaLojaPage /> },
          { path: 'pedidos/quadro', element: <PedidosQuadroPage /> },
          { path: 'entregadores', element: <EntregadoresPage /> },
          { path: 'lojas', element: <LojasListPage /> },
          { path: 'categorias', element: <CategoriasListPage /> },
          { path: 'atributos', element: <AtributosCategoriaListPage /> },
          { path: 'produtos', element: <ProdutosListPage2 /> },
          { path: 'produtos/novo', element: <ProdutoLojaFormPage /> },
          { path: 'produtos/:id', element: <ProdutoLojaFormPage /> },
          { path: 'cupons', element: <CuponsListPage /> },
          { path: 'mensalidades', element: <MensalidadesListPage /> },
          { path: 'devolucoes', element: <DevolucoesListPage /> },
          { path: 'avaliacoes', element: <AvaliacoesListPage /> },
          { path: 'desempenho', element: <AnalyticsLojaPage /> },
          { path: 'tema', element: <TemaEditorPage /> },
          { path: 'conteudo', element: <ConteudoLojaPage /> },
          { path: 'promocoes', element: <PromocoesLojaPage /> },
          { path: 'frete', element: <FreteLojaPage /> },
          { path: 'pagamentos', element: <PagamentosLojaPage /> },
          { path: 'clientes', element: <ClientesLojaAdminPage /> },
          { path: 'carrinhos-abandonados', element: <CarrinhosAbandonadosPage /> },
          { path: 'estoque', element: <EstoqueLojaPage /> },
          { path: 'configuracoes', element: <ConfiguracoesLojaPage /> },
          { path: 'equipe', element: <EquipeLojaPage /> },
          { path: 'pedidos', element: <PedidosListPage2 /> },
          { path: 'pedidos/:id', element: <PedidoLojaDetailPage /> },
        ],
      },
      {
        path: sincronizacaoNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={sincronizacaoNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="painel" replace /> },
          { path: 'painel', element: <PainelSincronizacaoPage /> },
          { path: 'registros', element: <RegistrosSincronizacaoListPage /> },
          { path: 'incidentes', element: <IncidentesPdvListPage /> },
          { path: 'intervencoes', element: <IntervencoesPdvListPage /> },
          { path: 'lotes', element: <LotesSincronizacaoListPage /> },
          { path: 'clientes-loja', element: <ClientesLojaListPage /> },
        ],
      },
      {
        path: producaoNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={producaoNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="fichas" replace /> },
          { path: 'fichas', element: <FichasListPage /> },
          { path: 'fichas/nova', element: <FichaFormPage /> },
          { path: 'fichas/:id', element: <FichaDetailPage /> },
          { path: 'fichas/:id/editar', element: <FichaFormPage /> },
          { path: 'perfis-preco', element: <PerfisPrecoPage /> },
          { path: 'ordens', element: <OrdensListPage /> },
          { path: 'painel', element: <PainelProducaoPage /> },
          { path: 'mrp', element: <MrpPage /> },
          { path: 'bloco-k', element: <BlocoKPage /> },
          { path: 'terceiros', element: <TerceirosPage /> },
          { path: 'centros-trabalho', element: <CentrosTrabalhoPage /> },
          { path: 'ordens/:id', element: <OrdemDetailPage /> },
        ],
      },
      {
        path: agentesNav.path.slice(1),
        element: (
          <RequireAuthority anyOf={agentesNav.requiredAuthorities}>
            <Outlet />
          </RequireAuthority>
        ),
        children: [
          { index: true, element: <Navigate to="central" replace /> },
          { path: 'central', element: <CentralAgentesPage /> },
          {
            path: 'credenciais',
            element: (
              <RequireAuthority anyOf={['AGENTES_GERENCIAR']}>
                <CredenciaisIaPage />
              </RequireAuthority>
            ),
          },
        ],
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
])

export default function AppRouter() {
  return <RouterProvider router={router} />
}
