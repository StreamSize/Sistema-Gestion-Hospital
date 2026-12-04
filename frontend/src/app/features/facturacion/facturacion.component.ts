import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { forkJoin, catchError, of } from 'rxjs';
import { FacturaService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { NotificacionService } from '../../core/services/notificacion.service';
import { Cita, Factura, FacturaRequest, ResumenCaja } from '../../shared/models';
import { mensajeError } from '../../core/utils/utils';

/** Tarifario referencial por especialidad (S/ con IGV incluido). El cajero puede modificar el importe. */
const TARIFARIO: { [especialidad: string]: number } = {
  'Medicina Física y Rehabilitación': 80,
  'Terapia Física': 60,
  'Terapia Ocupacional': 60,
  'Terapia de Lenguaje': 60,
  'Psicología': 70,
  'Medicina General': 50,
  'Cardiología': 90,
  'Dermatología': 80,
  'Pediatría': 70,
  'Neurología': 100,
  'Traumatología': 90
};
const TARIFA_POR_DEFECTO = 60;
const TASA_IGV = 0.18;

/**
 * Módulo de Caja y Facturación (Entregable 4 - RF12, RF13, RF14, HU09, HU10).
 * Simula el flujo real de caja: se elige la atención (cita), se emite Boleta o Factura
 * con IGV, se cobra (efectivo con vuelto, tarjeta, Yape/Plin, transferencia) o se deja
 * pendiente, y se puede imprimir o anular el comprobante.
 */
@Component({
  selector: 'app-facturacion',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './facturacion.component.html'
})
export class FacturacionComponent implements OnInit {
  facturas: Factura[] = [];
  resumen: ResumenCaja | null = null;
  citasFacturables: Cita[] = [];
  loading = true;

  // Filtros (RF14)
  busqueda = '';
  filtroEstado = '';
  filtroTipo = '';
  desde = '';
  hasta = '';

  readonly metodos = ['Efectivo', 'Tarjeta', 'Yape/Plin', 'Transferencia'];
  readonly empresa = {
    nombre: 'HOSPITAL DE REHABILITACIÓN - SALUD TOTAL',
    ruc: '20000000001',
    direccion: 'Callao - Perú'
  };

  // Modal nuevo cobro
  showNuevo = false;
  guardando = false;
  errorNuevo = '';
  filtroCita = '';
  citaSel: Cita | null = null;
  nueva = this.nuevaVacia();

  // Modal cobrar pendiente
  porCobrar: Factura | null = null;
  cobroMetodo = 'Efectivo';
  cobroRecibido: number | null = null;
  errorCobro = '';

  // Modal anular
  porAnular: Factura | null = null;
  motivoAnulacion = '';
  errorAnular = '';

  // Comprobante (ticket)
  ticket: Factura | null = null;

  constructor(private svc: FacturaService, private route: ActivatedRoute, private router: Router,
              private notif: NotificacionService, public auth: AuthService) {}

  ngOnInit(): void {
    this.cargar(true);
  }

  cargar(revisarQuery = false): void {
    this.loading = true;
    forkJoin({
      facturas: this.svc.listar().pipe(catchError(err => { this.notif.error(mensajeError(err, 'No se pudo cargar el historial de pagos.')); return of([] as Factura[]); })),
      resumen: this.svc.resumen().pipe(catchError(() => of(null))),
      citas: this.svc.citasFacturables().pipe(catchError(() => of([] as Cita[])))
    }).subscribe(({ facturas, resumen, citas }) => {
      this.facturas = facturas;
      this.resumen = resumen;
      this.citasFacturables = citas;
      this.loading = false;
      if (revisarQuery) this.abrirDesdeCita();
    });
  }

  /** Si se llega desde Citas con ?cita=ID se abre el cobro de esa cita. */
  private abrirDesdeCita(): void {
    const id = Number(this.route.snapshot.queryParamMap.get('cita'));
    if (!id) return;
    this.router.navigate([], { queryParams: {}, replaceUrl: true });
    const cita = this.citasFacturables.find(c => c.id === id);
    if (cita) {
      this.abrirNuevo();
      this.seleccionarCita(cita);
    } else {
      this.notif.aviso('Esa cita ya tiene un comprobante emitido o no se puede cobrar.');
    }
  }

  // ------------------------------------------------------------------ filtros / historial

  get facturasFiltradas(): Factura[] {
    const t = this.busqueda.trim().toLowerCase();
    return this.facturas.filter(f => {
      if (this.filtroEstado && f.estado !== this.filtroEstado) return false;
      if (this.filtroTipo && f.tipoComprobante !== this.filtroTipo) return false;
      const fecha = (f.fechaEmision || '').substring(0, 10);
      if (this.desde && fecha < this.desde) return false;
      if (this.hasta && fecha > this.hasta) return false;
      if (t) {
        const texto = [f.paciente?.usuario?.nombreCompleto, f.numeroComprobante, f.concepto, f.documentoCliente,
                       f.razonSocial, f.cita?.medico?.especialidad?.nombre].join(' ').toLowerCase();
        if (!texto.includes(t)) return false;
      }
      return true;
    });
  }

  get totalFiltrado(): number {
    return this.facturasFiltradas.filter(f => f.estado === 'Pagado').reduce((s, f) => s + Number(f.total), 0);
  }

  limpiarFiltros(): void {
    this.busqueda = ''; this.filtroEstado = ''; this.filtroTipo = ''; this.desde = ''; this.hasta = '';
  }

  claseEstado(e: string): string {
    switch (e) {
      case 'Pagado': return 'bg-success bg-opacity-10 text-success';
      case 'Pendiente': return 'bg-warning bg-opacity-10 text-warning-emphasis';
      default: return 'bg-danger bg-opacity-10 text-danger';
    }
  }

  // ------------------------------------------------------------------ nuevo cobro

  private nuevaVacia() {
    return {
      tipoComprobante: 'BOLETA' as 'BOLETA' | 'FACTURA',
      concepto: '',
      total: 0 as number | null,
      cobrarAhora: true,
      metodoPago: 'Efectivo',
      montoRecibido: null as number | null,
      documentoCliente: '',
      razonSocial: ''
    };
  }

  abrirNuevo(): void {
    this.nueva = this.nuevaVacia();
    this.citaSel = null;
    this.filtroCita = '';
    this.errorNuevo = '';
    this.showNuevo = true;
    // Se refresca la lista para no ofrecer citas ya cobradas
    this.svc.citasFacturables().subscribe({ next: c => this.citasFacturables = c, error: () => {} });
  }

  get citasFiltradas(): Cita[] {
    const t = this.filtroCita.trim().toLowerCase();
    const lista = !t ? this.citasFacturables : this.citasFacturables.filter(c =>
      c.paciente.usuario.nombreCompleto.toLowerCase().includes(t) ||
      c.paciente.documentoIdentidad.toLowerCase().includes(t) ||
      c.medico.usuario.nombreCompleto.toLowerCase().includes(t));
    return lista.slice(0, 30);
  }

  seleccionarCita(c: Cita): void {
    this.citaSel = c;
    const esp = c.medico.especialidad.nombre;
    this.nueva.concepto = `Atención de ${esp}` + (c.motivoConsulta ? ` - ${c.motivoConsulta}` : '');
    if (this.nueva.concepto.length > 300) this.nueva.concepto = this.nueva.concepto.substring(0, 300);
    this.nueva.total = TARIFARIO[esp] ?? TARIFA_POR_DEFECTO;
    this.nueva.documentoCliente = this.nueva.tipoComprobante === 'BOLETA' ? c.paciente.documentoIdentidad : '';
    this.nueva.montoRecibido = null;
    this.errorNuevo = '';
  }

  cambiarTipo(tipo: 'BOLETA' | 'FACTURA'): void {
    this.nueva.tipoComprobante = tipo;
    if (tipo === 'BOLETA') {
      this.nueva.documentoCliente = this.citaSel?.paciente.documentoIdentidad || '';
      this.nueva.razonSocial = '';
    } else {
      this.nueva.documentoCliente = '';
    }
  }

  get totalNuevo(): number { return this.redondear(Number(this.nueva.total) || 0); }
  get subtotalNuevo(): number { return this.redondear(this.totalNuevo / (1 + TASA_IGV)); }
  get igvNuevo(): number { return this.redondear(this.totalNuevo - this.subtotalNuevo); }
  get vueltoNuevo(): number {
    const r = Number(this.nueva.montoRecibido);
    return r ? this.redondear(r - this.totalNuevo) : 0;
  }

  billetesSugeridos(total: number): number[] {
    const base = [10, 20, 50, 100, 200];
    const s = new Set<number>([total]);
    base.forEach(b => { if (b >= total) s.add(b); });
    s.add(Math.ceil(total / 10) * 10);
    return Array.from(s).filter(v => v >= total).sort((a, b) => a - b).slice(0, 5);
  }

  validarNuevo(): string {
    if (!this.citaSel) return 'Seleccione la cita/atención que se va a cobrar.';
    const total = Number(this.nueva.total);
    if (!total || total <= 0) return 'Ingrese un importe mayor a cero.';
    if (Math.round(total * 100) !== total * 100) return 'El importe solo puede tener 2 decimales.';
    if (!this.nueva.concepto.trim()) return 'Ingrese el concepto del servicio.';
    if (this.nueva.tipoComprobante === 'FACTURA') {
      if (!/^(10|15|17|20)\d{9}$/.test(this.nueva.documentoCliente.trim())) return 'Ingrese un RUC válido de 11 dígitos (empieza con 10 o 20).';
      if (!this.nueva.razonSocial.trim()) return 'Ingrese la razón social de la empresa.';
    }
    if (this.nueva.cobrarAhora && this.nueva.metodoPago === 'Efectivo' && this.nueva.montoRecibido != null
        && Number(this.nueva.montoRecibido) < total) {
      return 'El monto recibido es menor al total a cobrar.';
    }
    return '';
  }

  emitir(): void {
    const err = this.validarNuevo();
    if (err) { this.errorNuevo = err; return; }
    const req: FacturaRequest = {
      citaId: this.citaSel!.id,
      tipoComprobante: this.nueva.tipoComprobante,
      concepto: this.nueva.concepto.trim(),
      total: this.totalNuevo,
      cobrarAhora: this.nueva.cobrarAhora,
      metodoPago: this.nueva.cobrarAhora ? this.nueva.metodoPago : undefined,
      montoRecibido: this.nueva.cobrarAhora && this.nueva.metodoPago === 'Efectivo' ? (this.nueva.montoRecibido ?? this.totalNuevo) : null,
      documentoCliente: this.nueva.documentoCliente.trim(),
      razonSocial: this.nueva.razonSocial.trim()
    };
    this.guardando = true;
    this.errorNuevo = '';
    this.svc.emitir(req).subscribe({
      next: f => {
        this.guardando = false;
        this.showNuevo = false;
        this.notif.exito(`Comprobante ${f.numeroComprobante} emitido (${f.estado}).`);
        this.ticket = f;
        this.cargar();
      },
      error: e => { this.guardando = false; this.errorNuevo = mensajeError(e, 'No se pudo emitir el comprobante.'); }
    });
  }

  // ------------------------------------------------------------------ cobrar pendiente

  abrirCobro(f: Factura): void {
    this.porCobrar = f;
    this.cobroMetodo = 'Efectivo';
    this.cobroRecibido = null;
    this.errorCobro = '';
  }

  get vueltoCobro(): number {
    if (!this.porCobrar || !this.cobroRecibido) return 0;
    return this.redondear(Number(this.cobroRecibido) - Number(this.porCobrar.total));
  }

  confirmarCobro(): void {
    if (!this.porCobrar) return;
    const total = Number(this.porCobrar.total);
    if (this.cobroMetodo === 'Efectivo' && this.cobroRecibido != null && Number(this.cobroRecibido) < total) {
      this.errorCobro = 'El monto recibido es menor al total.';
      return;
    }
    const recibido = this.cobroMetodo === 'Efectivo' ? (this.cobroRecibido ?? total) : null;
    this.guardando = true;
    this.svc.cobrar(this.porCobrar.id, this.cobroMetodo, recibido).subscribe({
      next: f => {
        this.guardando = false;
        this.porCobrar = null;
        this.notif.exito(`Cobro registrado: ${f.numeroComprobante}.`);
        this.ticket = f;
        this.cargar();
      },
      error: e => { this.guardando = false; this.errorCobro = mensajeError(e, 'No se pudo registrar el cobro.'); }
    });
  }

  // ------------------------------------------------------------------ anular

  abrirAnular(f: Factura): void {
    this.porAnular = f;
    this.motivoAnulacion = '';
    this.errorAnular = '';
  }

  confirmarAnulacion(): void {
    if (!this.porAnular) return;
    if (this.motivoAnulacion.trim().length < 5) { this.errorAnular = 'Describa el motivo de la anulación (mínimo 5 caracteres).'; return; }
    this.guardando = true;
    this.svc.anular(this.porAnular.id, this.motivoAnulacion.trim()).subscribe({
      next: f => {
        this.guardando = false;
        this.porAnular = null;
        this.notif.aviso(`Comprobante ${f.numeroComprobante} anulado. La cita queda disponible para un nuevo cobro.`);
        this.cargar();
      },
      error: e => { this.guardando = false; this.errorAnular = mensajeError(e, 'No se pudo anular el comprobante.'); }
    });
  }

  // ------------------------------------------------------------------ comprobante

  verTicket(f: Factura): void { this.ticket = f; }
  imprimir(): void { window.print(); }

  /** Monto en letras para el comprobante (ej.: OCHENTA Y 00/100 SOLES). */
  enLetras(monto: number): string {
    const entero = Math.floor(Number(monto));
    const cent = Math.round((Number(monto) - entero) * 100);
    return `${this.numeroALetras(entero)} Y ${String(cent).padStart(2, '0')}/100 SOLES`;
  }

  private numeroALetras(n: number): string {
    const u = ['CERO', 'UNO', 'DOS', 'TRES', 'CUATRO', 'CINCO', 'SEIS', 'SIETE', 'OCHO', 'NUEVE', 'DIEZ',
      'ONCE', 'DOCE', 'TRECE', 'CATORCE', 'QUINCE', 'DIECISÉIS', 'DIECISIETE', 'DIECIOCHO', 'DIECINUEVE', 'VEINTE',
      'VEINTIUNO', 'VEINTIDÓS', 'VEINTITRÉS', 'VEINTICUATRO', 'VEINTICINCO', 'VEINTISÉIS', 'VEINTISIETE', 'VEINTIOCHO', 'VEINTINUEVE'];
    const d = ['', '', '', 'TREINTA', 'CUARENTA', 'CINCUENTA', 'SESENTA', 'SETENTA', 'OCHENTA', 'NOVENTA'];
    const c = ['', 'CIENTO', 'DOSCIENTOS', 'TRESCIENTOS', 'CUATROCIENTOS', 'QUINIENTOS', 'SEISCIENTOS', 'SETECIENTOS', 'OCHOCIENTOS', 'NOVECIENTOS'];
    if (n < 30) return u[n];
    if (n < 100) return d[Math.floor(n / 10)] + (n % 10 ? ' Y ' + u[n % 10] : '');
    if (n === 100) return 'CIEN';
    if (n < 1000) return c[Math.floor(n / 100)] + (n % 100 ? ' ' + this.numeroALetras(n % 100) : '');
    if (n < 2000) return 'MIL' + (n % 1000 ? ' ' + this.numeroALetras(n % 1000) : '');
    if (n < 1000000) return this.numeroALetras(Math.floor(n / 1000)) + ' MIL' + (n % 1000 ? ' ' + this.numeroALetras(n % 1000) : '');
    return String(n);
  }

  private redondear(v: number): number { return Math.round(v * 100) / 100; }
}
