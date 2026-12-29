import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { FieldOperationGuardService } from '../services/field-operation-guard.service';
import { FeedbackService } from '../services/feedback.service';

export const distributionOrderOnlyGuard: CanActivateFn = async () => {
  const guard = inject(FieldOperationGuardService);
  const router = inject(Router);
  const feedback = inject(FeedbackService);
  if (await guard.isDistributionOrderOnly()) {
    await feedback.error('La distribution directe est désactivée. Créez une commande puis livrez-la.');
    return router.parseUrl('/orders');
  }
  return true;
};
