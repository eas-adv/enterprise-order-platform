import { Routes } from '@angular/router';
import { APPLICATION_ROLES } from './core/auth/auth.service';
import { roleGuard } from './core/auth/role.guard';
import { customerOnboardingEntryGuard } from './core/auth/customer-onboarding-entry.guard';

const placeholder = () =>
  import('./shared/feature-placeholder-page').then((module) => module.FeaturePlaceholderPage);

export const routes: Routes = [
  {
    path: 'auth/customer/verification-return',
    pathMatch: 'full',
    loadComponent: () =>
      import('./features/customer/verification-return/customer-verification-return-page').then(
        (module) => module.CustomerVerificationReturnPage,
      ),
    data: {
      pageTitle: 'Verificação de e-mail',
      pageDescription: 'Concluindo a autenticação da conta de cliente.',
    },
    title: 'Verificação de e-mail | Enterprise Order Platform',
  },
  {
    path: 'auth/staff/callback',
    pathMatch: 'full',
    loadComponent: () =>
      import('./features/public-home/public-home-page').then((module) => module.PublicHomePage),
    data: {
      pageTitle: 'Autenticação',
      pageDescription: 'Concluindo a autenticação da equipe.',
    },
    title: 'Autenticação | Enterprise Order Platform',
  },
  {
    path: '',
    pathMatch: 'full',
    canActivate: [customerOnboardingEntryGuard],
    loadComponent: () =>
      import('./features/public-home/public-home-page').then((module) => module.PublicHomePage),
    data: {
      pageTitle: 'Início',
      pageDescription: 'Conheça a plataforma e acesse sua conta.',
    },
    title: 'Início | Enterprise Order Platform',
  },
  {
    path: 'cadastro',
    canActivate: [roleGuard],
    loadComponent: () =>
      import('./features/customer/onboarding/customer-onboarding-page').then(
        (module) => module.CustomerOnboardingPage,
      ),
    data: {
      roles: ['CUSTOMER'],
      identity: 'customer',
      pageTitle: 'Cadastro de cliente',
      pageDescription: 'Solicitação e acompanhamento do cadastro vinculado à sua conta autenticada.',
    },
    title: 'Cadastro de cliente | Enterprise Order Platform',
  },
  {
    path: 'perfil',
    canActivate: [roleGuard, customerOnboardingEntryGuard],
    loadComponent: () =>
      import('./features/customer/profile/customer-profile-page').then(
        (module) => module.CustomerProfilePage,
      ),
    data: {
      roles: ['CUSTOMER'],
      identity: 'customer',
      pageTitle: 'Meu perfil',
      pageDescription: 'Consulte e atualize os dados cadastrais vinculados à sua conta.',
    },
    title: 'Perfil | Enterprise Order Platform',
  },
  {
    path: 'catalogo',
    canActivate: [roleGuard, customerOnboardingEntryGuard],
    loadComponent: () =>
      import('./features/customer/catalog/customer-catalog-page').then(
        (module) => module.CustomerCatalogPage,
      ),
    data: {
      roles: APPLICATION_ROLES,
      identity: 'either',
      pageTitle: 'Catálogo',
      pageDescription: 'Consulta de produtos ativos e disponibilidade atual.',
    },
    title: 'Catálogo | Enterprise Order Platform',
  },
  {
    path: 'estoque',
    canActivate: [roleGuard, customerOnboardingEntryGuard],
    loadComponent: () =>
      import('./features/inventory/inventory-page').then((module) => module.InventoryPage),
    data: {
      roles: APPLICATION_ROLES,
      identity: 'either',
      pageTitle: 'Estoque',
      pageDescription: 'Área de consulta de saldos e movimentações autorizadas de estoque.',
    },
    title: 'Estoque | Enterprise Order Platform',
  },
  {
    path: 'pedidos',
    canActivate: [roleGuard, customerOnboardingEntryGuard],
    loadComponent: () =>
      import('./features/customer/orders/customer-orders-page').then(
        (module) => module.CustomerOrdersPage,
      ),
    data: {
      roles: ['CUSTOMER', 'FULFILLMENT_OPERATOR', 'ADMINISTRATOR'],
      identity: 'either',
      pageTitle: 'Pedidos',
      pageDescription: 'Área de acompanhamento e gestão dos pedidos comerciais.',
    },
    title: 'Pedidos | Enterprise Order Platform',
  },
  {
    path: 'meus-pedidos',
    canActivate: [roleGuard, customerOnboardingEntryGuard],
    loadComponent: () =>
      import('./features/customer/orders/customer-order-history-page').then(
        (module) => module.CustomerOrderHistoryPage,
      ),
    data: {
      roles: ['CUSTOMER'],
      identity: 'customer',
      pageTitle: 'Meus pedidos',
      pageDescription: 'Consulte o histórico e os detalhes dos pedidos vinculados à sua conta.',
    },
    title: 'Meus pedidos | Enterprise Order Platform',
  },
  {
    path: 'processamento',
    canActivate: [roleGuard],
    loadComponent: () =>
      import('./features/processing/processing-page').then((module) => module.ProcessingPage),
    data: {
      roles: ['FULFILLMENT_OPERATOR', 'ADMINISTRATOR'],
      identity: 'staff',
      pageTitle: 'Processamento',
      pageDescription: 'Área de execução e conclusão das operações de atendimento dos pedidos.',
    },
    title: 'Processamento | Enterprise Order Platform',
  },
  {
    path: 'administracao/catalogo',
    canActivate: [roleGuard],
    loadComponent: () =>
      import('./features/administration/catalog-administration-page').then(
        (module) => module.CatalogAdministrationPage,
      ),
    data: {
      roles: ['ADMINISTRATOR'],
      identity: 'staff',
      pageTitle: 'Administração do catálogo',
      pageDescription: 'Cadastro, atualização e controle do ciclo de vida dos produtos.',
    },
    title: 'Administração do catálogo | Enterprise Order Platform',
  },
  {
    path: 'administracao/clientes',
    canActivate: [roleGuard],
    loadComponent: () =>
      import('./features/administration/customer-administration-page').then(
        (module) => module.CustomerAdministrationPage,
      ),
    data: {
      roles: ['ADMINISTRATOR'],
      identity: 'staff',
      pageTitle: 'Administração de clientes',
      pageDescription: 'Área administrativa para revisão de cadastros, decisões de ciclo de vida e histórico de auditoria.',
    },
    title: 'Administração de clientes | Enterprise Order Platform',
  },
  {
    path: 'acesso-negado',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Acesso negado',
      pageDescription: 'Você não possui autorização para acessar este recurso.',
    },
    title: 'Acesso negado | Enterprise Order Platform',
  },
  {
    path: '**',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Página não encontrada',
      pageDescription: 'O endereço solicitado não corresponde a uma área disponível na plataforma.',
    },
    title: 'Página não encontrada | Enterprise Order Platform',
  },
];
