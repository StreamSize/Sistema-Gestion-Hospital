import { Injectable, signal } from '@angular/core';

export interface Toast {
  id: number;
  tipo: 'success' | 'danger' | 'warning' | 'info';
  texto: string;
}

/** Avisos flotantes (esquina inferior derecha) para confirmar operaciones o mostrar errores. */
@Injectable({ providedIn: 'root' })
export class NotificacionService {
  readonly toasts = signal<Toast[]>([]);
  private seq = 0;

  exito(texto: string)  { this.mostrar('success', texto); }
  error(texto: string)  { this.mostrar('danger', texto, 7000); }
  aviso(texto: string)  { this.mostrar('warning', texto, 6000); }
  info(texto: string)   { this.mostrar('info', texto); }

  cerrar(id: number) { this.toasts.update(list => list.filter(t => t.id !== id)); }

  private mostrar(tipo: Toast['tipo'], texto: string, ms = 4000) {
    const id = ++this.seq;
    this.toasts.update(list => [...list.slice(-3), { id, tipo, texto }]);
    setTimeout(() => this.cerrar(id), ms);
  }
}
