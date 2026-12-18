import { HttpErrorResponse } from '@angular/common/http';

export function apiError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'No se pudo conectar con el backend. Verifica que este iniciado.';
    }
    const body: unknown = error.error;
    if (body && typeof body === 'object' && 'message' in body && typeof body.message === 'string') {
      const details = 'errors' in body && Array.isArray(body.errors)
        ? body.errors.filter((item): item is string => typeof item === 'string')
        : [];
      return [body.message, ...details].join(' ');
    }
    return `La solicitud fallo (HTTP ${error.status}).`;
  }
  return 'Ocurrio un error inesperado. Intenta nuevamente.';
}
