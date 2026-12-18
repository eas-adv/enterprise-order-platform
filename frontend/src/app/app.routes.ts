import { Routes } from '@angular/router';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    loadComponent: () => import('./features/home/home-page').then((module) => module.HomePage),
    title: 'Início | Enterprise Order Platform',
  },
  {
    path: 'perfil',
    loadComponent: () => import('./features/customer/customer-page').then((module) => module.CustomerPage),
    title: 'Perfil | Enterprise Order Platform',
  },
  {
    path: 'catalogo',
    loadComponent: () => import('./features/catalog/catalog-page').then((module) => module.CatalogPage),
    title: 'Catálogo | Enterprise Order Platform',
  },
  {
    path: 'estoque',
    loadComponent: () => import('./features/inventory/inventory-page').then((module) => module.InventoryPage),
    title: 'Estoque | Enterprise Order Platform',
  },
  {
    path: 'pedidos',
    loadComponent: () => import('./features/orders/orders-page').then((module) => module.OrdersPage),
    title: 'Pedidos | Enterprise Order Platform',
  },
  {
    path: 'processamento',
    loadComponent: () => import('./features/processing/processing-page').then((module) => module.ProcessingPage),
    title: 'Processamento | Enterprise Order Platform',
  },
  {
    path: 'administracao/clientes',
    loadComponent: () => import('./features/customer-administration/customer-administration-page').then((module) => module.CustomerAdministrationPage),
    title: 'Administração de clientes | Enterprise Order Platform',
  },
  {
    path: '**',
    loadComponent: () => import('./features/not-found/not-found-page').then((module) => module.NotFoundPage),
    title: 'Página não encontrada | Enterprise Order Platform',
  },
];
