import { Routes } from '@angular/router';
import { authGuard, roleGuard } from './core/guards/auth.guard';

export const routes: Routes = [
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  {
    path: 'login',
    loadComponent: () => import('./features/auth/login/login.component').then(m => m.LoginComponent)
  },
  {
    path: '',
    loadComponent: () => import('./shared/components/layout/layout.component').then(m => m.LayoutComponent),
    canActivate: [authGuard],
    children: [
      {
        path: 'dashboard',
        loadComponent: () => import('./features/dashboard/dashboard.component').then(m => m.DashboardComponent)
      },
      {
        path: 'pacientes',
        loadComponent: () => import('./features/pacientes/pacientes.component').then(m => m.PacientesComponent),
        canActivate: [roleGuard(['ADMIN', 'MEDICO'])]
      },
      {
        path: 'citas',
        loadComponent: () => import('./features/citas/citas.component').then(m => m.CitasComponent)
      },
      {
        path: 'medicos',
        loadComponent: () => import('./features/medicos/medicos.component').then(m => m.MedicosComponent),
        canActivate: [roleGuard(['ADMIN'])]
      },
      {
        path: 'facturacion',
        loadComponent: () => import('./features/facturacion/facturacion.component').then(m => m.FacturacionComponent),
        canActivate: [roleGuard(['ADMIN'])]
      }
    ]
  },
  { path: '**', redirectTo: 'dashboard' }
];