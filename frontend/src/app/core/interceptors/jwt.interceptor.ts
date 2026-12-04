import { Injectable } from '@angular/core';
import { HttpInterceptor, HttpRequest, HttpHandler, HttpEvent, HttpErrorResponse } from '@angular/common/http';
import { Observable, catchError, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';

@Injectable()
export class JwtInterceptor implements HttpInterceptor {
  constructor(private authService: AuthService) {}

  intercept(req: HttpRequest<any>, next: HttpHandler): Observable<HttpEvent<any>> {
    const token = this.authService.getToken();
    const esLogin = req.url.includes('/auth/login');
    if (token && !esLogin) {
      req = req.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
    }
    return next.handle(req).pipe(
      catchError((err: HttpErrorResponse) => {
        // Token vencido o inválido: se cierra la sesión para no dejar la pantalla "colgada"
        if (err.status === 401 && !esLogin && this.authService.isLoggedIn()) {
          this.authService.logout();
        }
        return throwError(() => err);
      })
    );
  }
}
