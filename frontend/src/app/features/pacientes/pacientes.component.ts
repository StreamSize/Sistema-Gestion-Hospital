import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { Subject, Subscription, debounceTime, distinctUntilChanged, switchMap, catchError, of } from 'rxjs';
import { PacienteService, CitaService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { NotificacionService } from '../../core/services/notificacion.service';
import { Paciente, PacienteRequest, Cita } from '../../shared/models';
import { mensajeError, aInputDate } from '../../core/utils/utils';

@Component({
  selector: 'app-pacientes',
  standalone: true,
  imports: [CommonModule, FormsModule, ReactiveFormsModule],
  templateUrl: './pacientes.component.html'
})
export class PacientesComponent implements OnInit, OnDestroy {
  pacientes: Paciente[] = [];
  loading = true;
  guardando = false;
  showModal = false;
  editando: Paciente | null = null;
  errorModal = '';
  busqueda = '';
  hoy = aInputDate(new Date());

  // Historial de citas (RF10)
  historialPaciente: Paciente | null = null;
  historial: Cita[] = [];
  cargandoHistorial = false;

  private busquedaSubject = new Subject<string>();
  private subBusqueda?: Subscription;

  form: FormGroup;
  readonly gruposSanguineos = ['A+', 'A-', 'B+', 'B-', 'AB+', 'AB-', 'O+', 'O-'];

  constructor(private svc: PacienteService, private citaSvc: CitaService, private fb: FormBuilder,
              public auth: AuthService, private notif: NotificacionService) {
    this.form = this.fb.group({
      nombreCompleto:     ['', [Validators.required, Validators.minLength(3), Validators.maxLength(150)]],
      email:              ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
      documentoIdentidad: ['', [Validators.required, Validators.pattern(/^[A-Za-z0-9]{8,12}$/)]],
      fechaNacimiento:    ['', Validators.required],
      sexo:               ['Femenino', Validators.required],
      grupoSanguineo:     [''],
      telefono:           ['', Validators.pattern(/^[0-9+ ]{6,20}$/)],
      direccion:          ['', Validators.maxLength(250)],
      alergiasConocidas:  ['', Validators.maxLength(500)],
      historialResumen:   ['', Validators.maxLength(1000)]
    });
  }

  ngOnInit(): void {
    this.cargar();
    this.subBusqueda = this.busquedaSubject.pipe(
      debounceTime(300),
      distinctUntilChanged(),
      switchMap(q => (q.trim() ? this.svc.buscar(q.trim()) : this.svc.listar()).pipe(
        catchError(err => { this.notif.error(mensajeError(err)); return of([] as Paciente[]); })
      ))
    ).subscribe(p => this.pacientes = p);
  }

  ngOnDestroy(): void { this.subBusqueda?.unsubscribe(); }

  cargar(): void {
    this.loading = true;
    this.svc.listar().subscribe({
      next: p => { this.pacientes = p; this.loading = false; },
      error: err => { this.loading = false; this.notif.error(mensajeError(err, 'No se pudo cargar la lista de pacientes.')); }
    });
  }

  onBuscar(q: string): void { this.busquedaSubject.next(q); }

  invalido(campo: string): boolean {
    const c = this.form.get(campo);
    return !!c && c.invalid && (c.touched || c.dirty);
  }

  abrirNuevo(): void {
    this.editando = null;
    this.errorModal = '';
    this.form.reset({ sexo: 'Femenino', grupoSanguineo: '' });
    this.showModal = true;
  }

  abrirEditar(p: Paciente): void {
    this.editando = p;
    this.errorModal = '';
    this.form.reset({
      nombreCompleto:     p.usuario.nombreCompleto,
      email:              p.usuario.email,
      documentoIdentidad: p.documentoIdentidad,
      fechaNacimiento:    p.fechaNacimiento,
      sexo:               p.sexo || 'Femenino',
      grupoSanguineo:     p.grupoSanguineo || '',
      telefono:           p.telefono || '',
      direccion:          p.direccion || '',
      alergiasConocidas:  p.alergiasConocidas || '',
      historialResumen:   p.historialResumen || ''
    });
    this.showModal = true;
  }

  cerrarModal(): void { if (!this.guardando) this.showModal = false; }

  guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      this.errorModal = 'Revise los campos marcados en rojo.';
      return;
    }
    const fn = this.form.value.fechaNacimiento as string;
    if (fn > this.hoy) { this.errorModal = 'La fecha de nacimiento no puede ser futura.'; return; }

    const v = this.form.value;
    const payload: PacienteRequest = {
      nombreCompleto: v.nombreCompleto.trim(),
      email: v.email.trim(),
      documentoIdentidad: v.documentoIdentidad.trim(),
      fechaNacimiento: v.fechaNacimiento,
      sexo: v.sexo,
      grupoSanguineo: v.grupoSanguineo || '',
      telefono: v.telefono || '',
      direccion: v.direccion || '',
      alergiasConocidas: v.alergiasConocidas || '',
      historialResumen: v.historialResumen || ''
    };
    this.guardando = true;
    this.errorModal = '';
    const obs = this.editando ? this.svc.actualizar(this.editando.id, payload) : this.svc.crear(payload);
    obs.subscribe({
      next: () => {
        this.guardando = false;
        this.showModal = false;
        this.notif.exito(this.editando ? 'Paciente actualizado correctamente.'
          : 'Paciente registrado. Su contraseña de acceso inicial es: Clinica2024');
        this.busqueda = '';
        this.cargar();
      },
      error: err => { this.guardando = false; this.errorModal = mensajeError(err, 'No se pudo guardar el paciente.'); }
    });
  }

  eliminar(p: Paciente): void {
    if (!confirm(`¿Eliminar al paciente ${p.usuario.nombreCompleto}? Esta acción no se puede deshacer.`)) return;
    this.svc.eliminar(p.id).subscribe({
      next: () => { this.notif.exito('Paciente eliminado.'); this.cargar(); },
      error: err => this.notif.error(mensajeError(err, 'No se pudo eliminar el paciente.'))
    });
  }

  verHistorial(p: Paciente): void {
    this.historialPaciente = p;
    this.historial = [];
    this.cargandoHistorial = true;
    this.citaSvc.porPaciente(p.id).subscribe({
      next: c => { this.historial = c; this.cargandoHistorial = false; },
      error: err => { this.cargandoHistorial = false; this.notif.error(mensajeError(err)); }
    });
  }

  edad(fechaNac: string): number {
    if (!fechaNac) return 0;
    const [y, m, d] = fechaNac.split('-').map(Number);
    const hoy = new Date();
    let e = hoy.getFullYear() - y;
    if (hoy.getMonth() + 1 < m || (hoy.getMonth() + 1 === m && hoy.getDate() < d)) e--;
    return e;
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
