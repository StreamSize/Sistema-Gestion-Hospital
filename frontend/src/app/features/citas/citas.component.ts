import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { Subscription, debounceTime, switchMap, of, catchError, tap } from 'rxjs';
import { CitaService, PacienteService, MedicoService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { NotificacionService } from '../../core/services/notificacion.service';
import { Cita, CitaRequest, Disponibilidad, Paciente, Medico } from '../../shared/models';
import { mensajeError, aInputDateTime, parseLocal, mismoDia } from '../../core/utils/utils';

type Vista = 'lista' | 'semana';
type Periodo = 'todas' | 'hoy' | 'semana' | 'proximas';

/**
 * Gestión de citas (Entregable 2 - RF06 a RF11).
 * - Control de solapamientos (RF07 / HU05): se consulta la disponibilidad
 *   mientras se llena el formulario y el backend vuelve a validar al guardar.
 * - Vista de lista y agenda semanal (RF08).
 */
@Component({
  selector: 'app-citas',
  standalone: true,
  imports: [CommonModule, FormsModule, ReactiveFormsModule],
  templateUrl: './citas.component.html'
})
export class CitasComponent implements OnInit, OnDestroy {
  citas: Cita[] = [];
  pacientes: Paciente[] = [];
  medicos: Medico[] = [];
  loading = true;

  // Filtros
  vista: Vista = 'lista';
  filtroEstado = 'Todas';
  filtroMedico: number | null = null;
  periodo: Periodo = 'todas';
  texto = '';
  readonly estados = ['Todas', 'Agendada', 'Asistió', 'Cancelada', 'No Se Presentó'];
  readonly duraciones = [15, 30, 45, 60, 90, 120];

  // Agenda semanal
  inicioSemana: Date = this.lunesDe(new Date());

  // Modal
  showModal = false;
  editando: Cita | null = null;
  guardando = false;
  errorModal = '';
  disponibilidad: Disponibilidad | null = null;
  verificando = false;
  minFecha = aInputDateTime(new Date());
  form: FormGroup;
  private subDisp?: Subscription;

  constructor(
    private citaSvc: CitaService,
    private pacienteSvc: PacienteService,
    private medicoSvc: MedicoService,
    private fb: FormBuilder,
    public auth: AuthService,
    private notif: NotificacionService,
    private router: Router
  ) {
    this.form = this.fb.group({
      paciente:       [null, Validators.required],
      medico:         [null, Validators.required],
      fechaHora:      ['', Validators.required],
      duracionMin:    [30, Validators.required],
      motivoConsulta: ['', Validators.maxLength(500)]
    });
  }

  get puedeGestionar(): boolean { return this.auth.hasRole('ADMIN') || this.auth.hasRole('MEDICO'); }
  get esAdmin(): boolean { return this.auth.hasRole('ADMIN'); }

  ngOnInit(): void {
    this.cargar();
    if (this.puedeGestionar) {
      this.pacienteSvc.listar().subscribe({ next: p => this.pacientes = p, error: () => this.pacientes = [] });
      this.medicoSvc.listar().subscribe({ next: m => this.medicos = m, error: () => this.medicos = [] });
    }

    // Verificación de disponibilidad en vivo (RF07)
    this.subDisp = this.form.valueChanges.pipe(
      debounceTime(400),
      switchMap(v => {
        this.errorModal = '';
        if (!this.showModal || !v.medico || !v.fechaHora || !v.duracionMin) {
          this.disponibilidad = null;
          return of(null);
        }
        if (parseLocal(v.fechaHora) < new Date()) {
          this.disponibilidad = { disponible: false, mensaje: 'La fecha y hora seleccionada ya pasó.', conflictos: [] };
          return of(null);
        }
        const ini = parseLocal(v.fechaHora);
        const minutosIni = ini.getHours() * 60 + ini.getMinutes();
        if (minutosIni < 7 * 60 || minutosIni + (+v.duracionMin) > 21 * 60) {
          this.disponibilidad = { disponible: false, mensaje: 'Fuera del horario de atención (07:00 – 21:00).', conflictos: [] };
          return of(null);
        }
        this.verificando = true;
        return this.citaSvc.disponibilidad(+v.medico, v.paciente ? +v.paciente : null, this.conSegundos(v.fechaHora),
                                           +v.duracionMin, this.editando?.id).pipe(
          tap(d => { this.disponibilidad = d; this.verificando = false; }),
          catchError(() => { this.verificando = false; this.disponibilidad = null; return of(null); })
        );
      })
    ).subscribe();
  }

  ngOnDestroy(): void { this.subDisp?.unsubscribe(); }

  cargar(): void {
    this.loading = true;
    this.citaSvc.listar().subscribe({
      next: c => { this.citas = c; this.loading = false; },
      error: err => { this.loading = false; this.notif.error(mensajeError(err, 'No se pudieron cargar las citas.')); }
    });
  }

  // ------------------------------------------------------------------ filtros

  get citasFiltradas(): Cita[] {
    const hoy = new Date();
    const finSemana = new Date(this.lunesDe(hoy)); finSemana.setDate(finSemana.getDate() + 7);
    const iniSemana = this.lunesDe(hoy);
    const t = this.texto.trim().toLowerCase();
    return this.citas.filter(c => {
      if (this.filtroEstado !== 'Todas' && c.estado !== this.filtroEstado) return false;
      if (this.filtroMedico && c.medico.id !== this.filtroMedico) return false;
      const f = parseLocal(c.fechaHora);
      if (this.periodo === 'hoy' && !mismoDia(f, hoy)) return false;
      if (this.periodo === 'semana' && (f < iniSemana || f >= finSemana)) return false;
      if (this.periodo === 'proximas' && f < hoy) return false;
      if (t && !(c.paciente.usuario.nombreCompleto.toLowerCase().includes(t)
              || c.medico.usuario.nombreCompleto.toLowerCase().includes(t)
              || (c.motivoConsulta || '').toLowerCase().includes(t))) return false;
      return true;
    });
  }

  contar(estado: string): number {
    return estado === 'Todas' ? this.citas.length : this.citas.filter(c => c.estado === estado).length;
  }

  // ------------------------------------------------------------------ agenda semanal (RF08)

  get diasSemana(): Date[] {
    return Array.from({ length: 7 }, (_, i) => {
      const d = new Date(this.inicioSemana);
      d.setDate(d.getDate() + i);
      return d;
    });
  }

  citasDelDia(dia: Date): Cita[] {
    return this.citas
      .filter(c => mismoDia(parseLocal(c.fechaHora), dia))
      .filter(c => !this.filtroMedico || c.medico.id === this.filtroMedico)
      .filter(c => this.filtroEstado === 'Todas' || c.estado === this.filtroEstado)
      .sort((a, b) => a.fechaHora.localeCompare(b.fechaHora));
  }

  esHoy(d: Date): boolean { return mismoDia(d, new Date()); }
  moverSemana(n: number): void {
    const d = new Date(this.inicioSemana);
    d.setDate(d.getDate() + n * 7);
    this.inicioSemana = d;
  }
  semanaActual(): void { this.inicioSemana = this.lunesDe(new Date()); }
  get finSemana(): Date { const d = new Date(this.inicioSemana); d.setDate(d.getDate() + 6); return d; }

  private lunesDe(d: Date): Date {
    const r = new Date(d.getFullYear(), d.getMonth(), d.getDate());
    const dia = (r.getDay() + 6) % 7; // lunes = 0
    r.setDate(r.getDate() - dia);
    return r;
  }

  claseEstado(e: string): string {
    switch (e) {
      case 'Asistió': return 'asistio';
      case 'Cancelada': return 'cancelada';
      case 'No Se Presentó': return 'noasistio';
      default: return 'agendada';
    }
  }

  badgeEstado(e: string): string {
    switch (e) {
      case 'Agendada': return 'bg-primary';
      case 'Asistió': return 'bg-success';
      case 'Cancelada': return 'bg-danger';
      default: return 'bg-secondary';
    }
  }

  horaFin(c: Cita): Date {
    const d = parseLocal(c.fechaHora);
    d.setMinutes(d.getMinutes() + (c.duracionMin || 30));
    return d;
  }

  // ------------------------------------------------------------------ modal agendar / reprogramar

  abrirNuevo(dia?: Date): void {
    this.editando = null;
    this.errorModal = '';
    this.disponibilidad = null;
    this.minFecha = aInputDateTime(new Date());
    let medicoInicial: number | null = this.filtroMedico;
    if (!medicoInicial && this.auth.hasRole('MEDICO')) {
      medicoInicial = this.medicos.find(m => m.usuario.email === this.auth.getUser()?.email)?.id ?? null;
    }
    let fecha = '';
    if (dia) {
      const d = new Date(dia); d.setHours(9, 0, 0, 0);
      if (d > new Date()) fecha = aInputDateTime(d);
    }
    this.form.reset({ paciente: null, medico: medicoInicial, fechaHora: fecha, duracionMin: 30, motivoConsulta: '' });
    this.showModal = true;
  }

  abrirEditar(c: Cita): void {
    if (c.estado !== 'Agendada' || !this.puedeGestionar) return;
    this.editando = c;
    this.errorModal = '';
    this.disponibilidad = null;
    this.minFecha = aInputDateTime(new Date());
    this.form.reset({
      paciente: c.paciente.id,
      medico: c.medico.id,
      fechaHora: c.fechaHora.substring(0, 16),
      duracionMin: c.duracionMin || 30,
      motivoConsulta: c.motivoConsulta || ''
    });
    this.showModal = true;
  }

  cerrarModal(): void { if (!this.guardando) { this.showModal = false; this.disponibilidad = null; } }

  usarSugerencia(): void {
    if (this.disponibilidad?.sugerencia) {
      this.form.patchValue({ fechaHora: this.disponibilidad.sugerencia.substring(0, 16) });
    }
  }

  get hayConflicto(): boolean { return !!this.disponibilidad && !this.disponibilidad.disponible; }

  guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.errorModal = 'Complete paciente, profesional, fecha/hora y duración.';
      return;
    }
    const v = this.form.value;
    if (parseLocal(v.fechaHora) < new Date()) {
      this.errorModal = 'No se puede agendar en una fecha u hora pasada.';
      return;
    }
    if (this.hayConflicto) {
      this.errorModal = this.disponibilidad!.mensaje;
      return;
    }
    const payload: CitaRequest = {
      pacienteId: +v.paciente,
      medicoId: +v.medico,
      fechaHora: this.conSegundos(v.fechaHora),
      duracionMin: +v.duracionMin,
      motivoConsulta: (v.motivoConsulta || '').trim()
    };
    this.guardando = true;
    this.errorModal = '';
    const obs = this.editando ? this.citaSvc.actualizar(this.editando.id, payload) : this.citaSvc.crear(payload);
    const esEdicion = !!this.editando;
    obs.subscribe({
      next: () => {
        this.guardando = false;
        this.showModal = false;
        this.disponibilidad = null;
        this.notif.exito(esEdicion ? 'Cita reprogramada correctamente.' : 'Cita agendada correctamente.');
        this.cargar();
      },
      error: (err: HttpErrorResponse) => {
        this.guardando = false;
        this.errorModal = mensajeError(err, 'No se pudo guardar la cita.');
        // El backend devuelve el detalle del cruce de horario (409)
        if (err.status === 409 && err.error?.detalle) this.disponibilidad = err.error.detalle as Disponibilidad;
      }
    });
  }

  // ------------------------------------------------------------------ acciones

  cambiarEstado(c: Cita, estado: string): void {
    const textos: { [k: string]: string } = {
      'Asistió': '¿Confirmar que el paciente asistió a la cita?',
      'No Se Presentó': '¿Marcar que el paciente NO se presentó?',
      'Cancelada': '¿Cancelar esta cita? El horario quedará libre para otro paciente.'
    };
    if (!confirm(textos[estado] || '¿Confirmar cambio?')) return;
    this.citaSvc.cambiarEstado(c.id, estado).subscribe({
      next: () => { this.notif.exito(`Cita marcada como "${estado}".`); this.cargar(); },
      error: err => this.notif.error(mensajeError(err, 'No se pudo cambiar el estado.'))
    });
  }

  facturar(c: Cita): void {
    this.router.navigate(['/facturacion'], { queryParams: { cita: c.id } });
  }

  private conSegundos(v: string): string {
    return v.length === 16 ? `${v}:00` : v;
  }
}
