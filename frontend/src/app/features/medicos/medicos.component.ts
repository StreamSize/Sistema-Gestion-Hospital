import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule, FormBuilder, FormGroup, Validators } from '@angular/forms';
import { MedicoService, EspecialidadService } from '../../core/services/api.service';
import { NotificacionService } from '../../core/services/notificacion.service';
import { Medico, MedicoRequest, Especialidad } from '../../shared/models';
import { mensajeError } from '../../core/utils/utils';

/** Gestión de profesionales (Entregable 3 - RF05 / HU03 / CU03). */
@Component({
  selector: 'app-medicos',
  standalone: true,
  imports: [CommonModule, FormsModule, ReactiveFormsModule],
  templateUrl: './medicos.component.html'
})
export class MedicosComponent implements OnInit {
  medicos: Medico[] = [];
  especialidades: Especialidad[] = [];
  loading = true;
  guardando = false;
  showModal = false;
  editando: Medico | null = null;
  errorModal = '';
  filtro = '';

  form: FormGroup;

  constructor(private svc: MedicoService, private espSvc: EspecialidadService,
              private fb: FormBuilder, private notif: NotificacionService) {
    this.form = this.fb.group({
      nombreCompleto: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(150)]],
      email:          ['', [Validators.required, Validators.email, Validators.maxLength(150)]],
      especialidad:   ['', [Validators.required, Validators.maxLength(100)]],
      numeroColegio:  ['', [Validators.required, Validators.maxLength(50)]],
      telefono:       ['', Validators.pattern(/^[0-9+ ]{6,20}$/)],
      password:       ['', Validators.minLength(6)]
    });
  }

  ngOnInit(): void {
    this.cargar();
    this.cargarEspecialidades();
  }

  get medicosFiltrados(): Medico[] {
    const f = this.filtro.trim().toLowerCase();
    if (!f) return this.medicos;
    return this.medicos.filter(m =>
      m.usuario.nombreCompleto.toLowerCase().includes(f) ||
      m.especialidad.nombre.toLowerCase().includes(f) ||
      m.numeroColegio.toLowerCase().includes(f));
  }

  cargar(): void {
    this.loading = true;
    this.svc.listar().subscribe({
      next: m => { this.medicos = m; this.loading = false; },
      error: err => { this.loading = false; this.notif.error(mensajeError(err, 'No se pudo cargar la lista de médicos.')); }
    });
  }

  cargarEspecialidades(): void {
    this.espSvc.listar().subscribe({
      next: e => this.especialidades = e,
      error: () => this.especialidades = []
    });
  }

  invalido(campo: string): boolean {
    const c = this.form.get(campo);
    return !!c && c.invalid && (c.touched || c.dirty);
  }

  inicial(m: Medico): string {
    const n = (m.usuario?.nombreCompleto || 'M').replace(/^(Dr\.?|Dra\.?|Lic\.?|Tf\.?)\s+/i, '');
    return n.charAt(0).toUpperCase();
  }

  abrirNuevo(): void {
    this.editando = null;
    this.errorModal = '';
    this.form.reset({ nombreCompleto: '', email: '', especialidad: '', numeroColegio: '', telefono: '', password: '' });
    this.showModal = true;
  }

  abrirEditar(m: Medico): void {
    this.editando = m;
    this.errorModal = '';
    this.form.reset({
      nombreCompleto: m.usuario.nombreCompleto,
      email:          m.usuario.email,
      especialidad:   m.especialidad.nombre,
      numeroColegio:  m.numeroColegio,
      telefono:       m.telefono || '',
      password:       ''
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
    const v = this.form.value;
    const payload: MedicoRequest = {
      nombreCompleto: v.nombreCompleto.trim(),
      email:          v.email.trim(),
      especialidad:   v.especialidad.trim(),
      numeroColegio:  v.numeroColegio.trim(),
      telefono:       (v.telefono || '').trim(),
      password:       v.password || ''
    };
    this.guardando = true;
    this.errorModal = '';
    const esNuevo = !this.editando;
    const obs = this.editando ? this.svc.actualizar(this.editando.id, payload) : this.svc.crear(payload);
    obs.subscribe({
      next: m => {
        this.guardando = false;
        this.showModal = false;
        this.notif.exito(esNuevo
          ? `Profesional registrado. Acceso: ${m.usuario.email} / ${payload.password || 'Clinica2024'}`
          : 'Datos del profesional actualizados.');
        this.cargar();
        this.cargarEspecialidades();
      },
      error: err => { this.guardando = false; this.errorModal = mensajeError(err, 'No se pudo guardar el profesional.'); }
    });
  }

  eliminar(m: Medico): void {
    if (!confirm(`¿Eliminar a ${m.usuario.nombreCompleto}? También se eliminará su cuenta de acceso.`)) return;
    this.svc.eliminar(m.id).subscribe({
      next: () => { this.notif.exito('Profesional eliminado.'); this.cargar(); },
      error: err => this.notif.error(mensajeError(err, 'No se pudo eliminar el profesional.'))
    });
  }
}
