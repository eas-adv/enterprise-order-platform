import { Routes } from '@angular/router';

const placeholder = () =>
  import('./shared/feature-placeholder-page').then((module) => module.FeaturePlaceholderPage);

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Visão geral',
      pageDescription: 'Ponto de entrada da plataforma de gestão de pedidos e operações.',
    },
    title: 'Início | Enterprise Order Platform',
  },
  {
    path: 'perfil',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Meu perfil',
      pageDescription: 'Área reservada à consulta e atualização do perfil do cliente.',
    },
    title: 'Perfil | Enterprise Order Platform',
  },
  {
    path: 'catalogo',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Catálogo',
      pageDescription: 'Área de consulta de produtos e, futuramente, manutenção administrativa do catálogo.',
    },
    title: 'Catálogo | Enterprise Order Platform',
  },
  {
    path: 'estoque',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Estoque',
      pageDescription: 'Área operacional de consulta de saldos e movimentações autorizadas de estoque.',
    },
    title: 'Estoque | Enterprise Order Platform',
  },
  {
    path: 'pedidos',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Pedidos',
      pageDescription: 'Área de acompanhamento e gestão dos pedidos comerciais.',
    },
    title: 'Pedidos | Enterprise Order Platform',
  },
  {
    path: 'processamento',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Processamento',
      pageDescription: 'Área de execução e conclusão das operações de atendimento dos pedidos.',
    },
    title: 'Processamento | Enterprise Order Platform',
  },
  {
    path: 'administracao/clientes',
    loadComponent: placeholder,
    data: {
      pageTitle: 'Administração de clientes',
      pageDescription: 'Área administrativa para provisionamento e alteração de status de clientes.',
    },
    title: 'Administração de clientes | Enterprise Order Platform',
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
