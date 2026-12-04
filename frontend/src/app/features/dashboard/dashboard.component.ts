import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { Subscription, interval, startWith, switchMap, forkJoin, catchError, of } from 'rxjs';
import { DashboardService, CitaService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { DashboardStats, Cita } from '../../shared/models';
import { mensajeError, parseLocal, mismoDia } from '../../core/utils/utils';

/**
 * Panel administrativo (Entregable 1 - RF15 / RF16 / HU11).
 * Los indicadores se leen de la base de datos y se refrescan automáticamente
 * cada 30 segundos (y cada vez que se entra al dashboard).
 */
@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './dashboard.component.html'
})
export class DashboardComponent implements OnInit, OnDestroy {
  stats: DashboardStats | null = null;
  citasRecientes: Cita[] = [];
  citasDeHoy: Cita[] = [];
  loading = true;
  error = '';
  ultimaActualizacion: Date | null = null;
  private sub?: Subscription;
  readonly REFRESCO_MS = 30000;

  constructor(private dashSvc: DashboardService, private citaSvc: CitaService, public auth: AuthService) {}

  get esAdmin(): boolean { return this.auth.hasRole('ADMIN'); }
  get esPaciente(): boolean { return this.auth.hasRole('PACIENTE'); }

  ngOnInit(): void {
    this.sub = interval(this.REFRESCO_MS).pipe(
      startWith(0),
      switchMap(() => this.cargarDatos())
    ).subscribe();
  }

  ngOnDestroy(): void { this.sub?.unsubscribe(); }

  refrescar(): void {
    this.loading = true;
    this.cargarDatos().subscribe();
  }

  private cargarDatos() {
    return forkJoin({
      stats: this.dashSvc.stats().pipe(catchError(err => { this.error = mensajeError(err); return of(null); })),
      citas: this.citaSvc.listar().pipe(catchError(() => of([] as Cita[])))
    }).pipe(
      switchMap(({ stats, citas }) => {
        if (stats) { this.stats = stats; this.error = ''; }
        const hoy = new Date();
        this.citasRecientes = citas.slice(0, 6);
        this.citasDeHoy = citas
          .filter(c => mismoDia(parseLocal(c.fechaHora), hoy) && c.estado !== 'Cancelada')
          .sort((a, b) => a.fechaHora.localeCompare(b.fechaHora));
        this.ultimaActualizacion = new Date();
        this.loading = false;
        return of(true);
      })
    );
  }

  /** Altura relativa de cada barra del gráfico de ingresos. */
  alturaBarra(total: number): number {
    const dias = this.stats?.finanzas?.ingresos7Dias ?? [];
    const max = Math.max(...dias.map(d => Number(d.total)), 1);
    return Math.round((Number(total) / max) * 100);
  }

  porcentaje(valor: number): number {
    const t = this.stats?.totalCitas || 0;
    return t ? Math.round((valor / t) * 100) : 0;
  }

  badgeEstado(e: string): string {
    switch (e) {
      case 'Agendada': return 'bg-primary';
      case 'Asistió': return 'bg-success';
      case 'Cancelada': return 'bg-danger';
      default: return 'bg-secondary';
    }
  }
}
