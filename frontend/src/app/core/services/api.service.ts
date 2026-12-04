import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';
import {
  Paciente, PacienteRequest, Medico, MedicoRequest, Especialidad, Cita, CitaRequest,
  Disponibilidad, DashboardStats, Factura, FacturaRequest, ResumenCaja
} from '../../shared/models';

const API = environment.apiUrl;

@Injectable({ providedIn: 'root' })
export class PacienteService {
  constructor(private http: HttpClient) {}
  listar(): Observable<Paciente[]> { return this.http.get<Paciente[]>(`${API}/pacientes`); }
  obtener(id: number): Observable<Paciente> { return this.http.get<Paciente>(`${API}/pacientes/${id}`); }
  buscar(q: string): Observable<Paciente[]> { return this.http.get<Paciente[]>(`${API}/pacientes/buscar`, { params: new HttpParams().set('q', q) }); }
  crear(p: PacienteRequest): Observable<Paciente> { return this.http.post<Paciente>(`${API}/pacientes`, p); }
  actualizar(id: number, p: PacienteRequest): Observable<Paciente> { return this.http.put<Paciente>(`${API}/pacientes/${id}`, p); }
  eliminar(id: number): Observable<void> { return this.http.delete<void>(`${API}/pacientes/${id}`); }
}

@Injectable({ providedIn: 'root' })
export class MedicoService {
  constructor(private http: HttpClient) {}
  listar(): Observable<Medico[]> { return this.http.get<Medico[]>(`${API}/medicos`); }
  obtener(id: number): Observable<Medico> { return this.http.get<Medico>(`${API}/medicos/${id}`); }
  crear(m: MedicoRequest): Observable<Medico> { return this.http.post<Medico>(`${API}/medicos`, m); }
  actualizar(id: number, m: MedicoRequest): Observable<Medico> { return this.http.put<Medico>(`${API}/medicos/${id}`, m); }
  eliminar(id: number): Observable<void> { return this.http.delete<void>(`${API}/medicos/${id}`); }
}

@Injectable({ providedIn: 'root' })
export class EspecialidadService {
  constructor(private http: HttpClient) {}
  listar(): Observable<Especialidad[]> { return this.http.get<Especialidad[]>(`${API}/especialidades`); }
}

@Injectable({ providedIn: 'root' })
export class CitaService {
  constructor(private http: HttpClient) {}
  listar(): Observable<Cita[]> { return this.http.get<Cita[]>(`${API}/citas`); }
  obtener(id: number): Observable<Cita> { return this.http.get<Cita>(`${API}/citas/${id}`); }
  porEstado(estado: string): Observable<Cita[]> { return this.http.get<Cita[]>(`${API}/citas/estado/${estado}`); }
  porPaciente(id: number): Observable<Cita[]> { return this.http.get<Cita[]>(`${API}/citas/paciente/${id}`); }
  disponibilidad(medicoId: number, pacienteId: number | null, fechaHora: string, duracionMin: number, excluirId?: number | null): Observable<Disponibilidad> {
    let params = new HttpParams()
      .set('medicoId', medicoId)
      .set('fechaHora', fechaHora)
      .set('duracionMin', duracionMin);
    if (pacienteId) params = params.set('pacienteId', pacienteId);
    if (excluirId) params = params.set('excluirId', excluirId);
    return this.http.get<Disponibilidad>(`${API}/citas/disponibilidad`, { params });
  }
  crear(c: CitaRequest): Observable<Cita> { return this.http.post<Cita>(`${API}/citas`, c); }
  actualizar(id: number, c: CitaRequest): Observable<Cita> { return this.http.put<Cita>(`${API}/citas/${id}`, c); }
  cambiarEstado(id: number, estado: string): Observable<Cita> { return this.http.patch<Cita>(`${API}/citas/${id}/estado`, { estado }); }
  eliminar(id: number): Observable<void> { return this.http.delete<void>(`${API}/citas/${id}`); }
}

@Injectable({ providedIn: 'root' })
export class FacturaService {
  constructor(private http: HttpClient) {}
  listar(): Observable<Factura[]> { return this.http.get<Factura[]>(`${API}/facturas`); }
  resumen(): Observable<ResumenCaja> { return this.http.get<ResumenCaja>(`${API}/facturas/resumen`); }
  citasFacturables(): Observable<Cita[]> { return this.http.get<Cita[]>(`${API}/facturas/citas-facturables`); }
  emitir(f: FacturaRequest): Observable<Factura> { return this.http.post<Factura>(`${API}/facturas`, f); }
  cobrar(id: number, metodoPago: string, montoRecibido: number | null): Observable<Factura> {
    return this.http.patch<Factura>(`${API}/facturas/${id}/cobrar`, { metodoPago, montoRecibido });
  }
  anular(id: number, motivo: string): Observable<Factura> {
    return this.http.patch<Factura>(`${API}/facturas/${id}/anular`, { motivo });
  }
}

@Injectable({ providedIn: 'root' })
export class DashboardService {
  constructor(private http: HttpClient) {}
  stats(): Observable<DashboardStats> { return this.http.get<DashboardStats>(`${API}/dashboard/stats`); }
}
