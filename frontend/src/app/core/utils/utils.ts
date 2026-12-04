import { HttpErrorResponse } from '@angular/common/http';

/** Extrae un mensaje legible de un error HTTP del backend. */
export function mensajeError(err: unknown, porDefecto = 'Ocurrió un error inesperado.'): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0) {
      return 'No se pudo conectar con el servidor. Verifique que el backend (Spring Boot) esté encendido en el puerto 8080.';
    }
    const body: any = err.error;
    if (body && typeof body === 'object' && body.mensaje) return body.mensaje;
    if (typeof body === 'string' && body.trim().length > 0 && body.length < 300) return body;
    if (err.status === 403) return 'No tiene permisos para realizar esta acción.';
    if (err.status === 404) return 'El registro no existe.';
    return `${porDefecto} (código ${err.status})`;
  }
  return porDefecto;
}

/** Convierte una fecha local a 'YYYY-MM-DDTHH:mm' (formato de <input type="datetime-local">) sin desfase de zona. */
export function aInputDateTime(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}`;
}

/** 'YYYY-MM-DD' en hora local. */
export function aInputDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}

/** Parsea 'YYYY-MM-DDTHH:mm[:ss]' como hora local (no UTC). */
export function parseLocal(s: string): Date {
  const [f, h = '00:00'] = s.split('T');
  const [y, m, d] = f.split('-').map(Number);
  const [hh, mm] = h.split(':').map(Number);
  return new Date(y, (m || 1) - 1, d || 1, hh || 0, mm || 0);
}

export function mismoDia(a: Date, b: Date): boolean {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}
