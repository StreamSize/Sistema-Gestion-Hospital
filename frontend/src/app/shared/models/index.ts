// models/index.ts - Modelos del dominio

export interface Rol {
  id: number;
  nombre: string;
}

export interface Usuario {
  id: number;
  nombreCompleto: string;
  email: string;
  rol: Rol;
  activo: boolean;
}

export interface Especialidad {
  id: number;
  nombre: string;
}

export interface Medico {
  id: number;
  usuario: Usuario;
  especialidad: Especialidad;
  numeroColegio: string;
  telefono?: string;
}

export interface MedicoRequest {
  nombreCompleto: string;
  email: string;
  password?: string;
  especialidad: string;
  numeroColegio: string;
  telefono?: string;
}

export interface Paciente {
  id: number;
  usuario: Usuario;
  documentoIdentidad: string;
  fechaNacimiento: string;
  sexo: string;
  grupoSanguineo?: string;
  telefono?: string;
  direccion?: string;
  alergiasConocidas?: string;
  historialResumen?: string;
}

export interface PacienteRequest {
  nombreCompleto: string;
  email: string;
  documentoIdentidad: string;
  fechaNacimiento: string;
  sexo: string;
  grupoSanguineo?: string;
  telefono?: string;
  direccion?: string;
  alergiasConocidas?: string;
  historialResumen?: string;
}

export type EstadoCita = 'Agendada' | 'Asistió' | 'Cancelada' | 'No Se Presentó';

export interface Cita {
  id: number;
  paciente: Paciente;
  medico: Medico;
  fechaHora: string;
  duracionMin: number;
  estado: EstadoCita;
  motivoConsulta?: string;
}

export interface CitaRequest {
  pacienteId: number;
  medicoId: number;
  fechaHora: string;
  duracionMin: number;
  motivoConsulta?: string;
}

export interface ConflictoCita {
  tipo: 'PROFESIONAL' | 'PACIENTE';
  citaId: number;
  inicio: string;
  fin: string;
  paciente: string;
  medico: string;
}

export interface Disponibilidad {
  disponible: boolean;
  mensaje: string;
  conflictos: ConflictoCita[];
  sugerencia?: string | null;
}

export type EstadoFactura = 'Pendiente' | 'Pagado' | 'Anulado';

export interface Factura {
  id: number;
  paciente: Paciente;
  cita?: Cita;
  total: number;
  subtotal: number;
  igv: number;
  estado: EstadoFactura;
  concepto: string;
  fechaEmision: string;
  fechaPago?: string;
  tipoComprobante: 'BOLETA' | 'FACTURA';
  serie: string;
  numero: number;
  numeroComprobante: string;
  metodoPago?: string;
  montoRecibido?: number;
  vuelto?: number;
  documentoCliente?: string;
  razonSocial?: string;
  motivoAnulacion?: string;
  usuarioRegistro?: string;
}

export interface FacturaRequest {
  citaId: number;
  tipoComprobante: 'BOLETA' | 'FACTURA';
  concepto: string;
  total: number;
  cobrarAhora: boolean;
  metodoPago?: string;
  montoRecibido?: number | null;
  documentoCliente?: string;
  razonSocial?: string;
}

export interface ResumenCaja {
  recaudadoHoy: number;
  recaudadoMes: number;
  porCobrar: number;
  comprobantesPendientes: number;
  comprobantesHoy: number;
  anulados: number;
  porMetodoHoy: { [metodo: string]: number };
  ingresos7Dias: { fecha: string; total: number }[];
}

export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  tipo: string;
  id: number;
  email: string;
  nombre: string;
  rol: string;
}

export interface DashboardStats {
  totalPacientes: number;
  totalMedicos: number;
  totalCitas: number;
  citasHoy: number;
  citasAgendadas: number;
  citasAsistidas: number;
  citasCanceladas: number;
  citasNoAsistio: number;
  finanzas?: ResumenCaja;
  actualizado: string;
}
