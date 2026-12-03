import { HttpErrorResponse } from '@angular/common/http';

export function formatApiError(err: unknown, fallback = 'Une erreur est survenue.'): string {
  if (!(err instanceof HttpErrorResponse)) {
    return fallback;
  }
  if (err.status === 0) {
    return 'Impossible de contacter le serveur backend (port 8081).';
  }
  const body = err.error;
  if (body && typeof body === 'object') {
    if (body.champs && typeof body.champs === 'object') {
      const details = Object.entries(body.champs)
        .map(([k, v]) => `${k} : ${v}`)
        .join(' | ');
      if (details) return details;
    }
    if (typeof body.message === 'string' && body.message.trim()) {
      return body.message;
    }
  }
  if (err.status === 401) {
    return 'Session expirée ou non authentifiée. Veuillez vous reconnecter.';
  }
  if (err.status === 403) {
    return 'Accès refusé : votre rôle ne permet pas cette action.';
  }
  if (err.status === 404) {
    return 'Ressource introuvable.';
  }
  if (err.status === 409) {
    return 'Conflit métier : opération impossible dans cet état.';
  }
  return fallback;
}
