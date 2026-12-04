import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AuthService } from '../services/auth.service';

export const permissionGuard = (...codes: string[]): CanActivateFn => {
  return () => {
    const auth = inject(AuthService);
    if (auth.aAuMoinsUnePermission(codes)) return true;
    const routeur = inject(Router);
    return routeur.createUrlTree(['/interdit']);
  };
};
