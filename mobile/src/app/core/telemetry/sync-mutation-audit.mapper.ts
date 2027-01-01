import { MobileActivityCategory, MobileActivityEventType } from './mobile-activity-event.types';

export interface MappedMutationAudit {
  category: MobileActivityCategory;
  eventType: MobileActivityEventType;
}

export function mapSyncMutationToActivityEvent(
  aggregateType: string,
  operation: string,
): MappedMutationAudit | null {
  const agg = (aggregateType || '').toUpperCase();
  const op = (operation || '').toUpperCase();

  // Opérations Chef de recouvrement (RM)
  switch (agg) {
    case 'RM_FIELD_VISIT':
      return { category: 'RM_ACTION', eventType: 'RM_FIELD_VISIT_RECORDED' };
    case 'RM_PAYMENT_PROMISE':
      return { category: 'RM_ACTION', eventType: 'RM_PAYMENT_PROMISE_RECORDED' };
    case 'RM_CREDIT_FIELD_CONTROL':
      return { category: 'RM_ACTION', eventType: 'RM_CREDIT_FIELD_CONTROL' };
    case 'RM_TONTINE_FIELD_CONTROL':
      return { category: 'RM_ACTION', eventType: 'RM_TONTINE_FIELD_CONTROL' };
    case 'RM_CREDIT_CARNET_VERIFICATION':
      return { category: 'RM_ACTION', eventType: 'RM_CREDIT_CARNET_VERIFIED' };
    case 'RM_TONTINE_CARNET_VERIFICATION':
      return { category: 'RM_ACTION', eventType: 'RM_TONTINE_CARNET_VERIFIED' };
    case 'RM_SOCIETY_SHARE':
      return { category: 'RM_ACTION', eventType: 'RM_SOCIETY_SHARE_ADJUSTED' };
    case 'RM_CLOSE_CREDIT':
      return { category: 'RM_ACTION', eventType: 'RM_CLOSE_CREDIT' };
    case 'RM_CASH_REMITTANCE':
      return { category: 'RM_ACTION', eventType: 'RM_CASH_REMITTANCE_CREATED' };
    case 'RM_COLLECTOR_ASSIGN':
      return { category: 'RM_ACTION', eventType: 'RM_COLLECTOR_ASSIGNED' };
    case 'RM_CLIENT_CONTACT':
      return { category: 'RM_ACTION', eventType: 'RM_CLIENT_CONTACT_UPDATED' };
    case 'RM_TONTINE_ENROL':
      return { category: 'RM_ACTION', eventType: 'RM_TONTINE_ENROLLED' };
    default:
      break;
  }

  // Opérations Commerciales
  if (agg === 'LOCALITY') {
    return { category: 'BUSINESS', eventType: 'LOCALITY_CREATED' };
  }
  if (agg === 'CLIENT') {
    if (op === 'RENEW') {
      return { category: 'BUSINESS', eventType: 'CLIENT_RENEWED' };
    }
    return {
      category: 'BUSINESS',
      eventType: op === 'CREATE' ? 'CLIENT_CREATED' : 'CLIENT_UPDATED',
    };
  }
  if (agg === 'DISTRIBUTION') {
    if (op === 'CANCEL' || op === 'DELETE') {
      return { category: 'BUSINESS', eventType: 'DISTRIBUTION_CANCELLED' };
    }
    return {
      category: 'BUSINESS',
      eventType: op === 'CREATE' ? 'DISTRIBUTION_CREATED' : 'DISTRIBUTION_UPDATED',
    };
  }
  if (agg === 'RECOVERY') {
    return { category: 'BUSINESS', eventType: 'RECOVERY_RECORDED' };
  }
  if (agg === 'RELIQUAT') {
    return { category: 'BUSINESS', eventType: 'RELIQUAT_UPDATED' };
  }
  if (agg === 'ORDER') {
    return {
      category: 'BUSINESS',
      eventType: op === 'SOLD' ? 'ORDER_SOLD' : 'ORDER_CREATED',
    };
  }
  if (agg === 'TONTINE_MEMBER') {
    return { category: 'BUSINESS', eventType: 'TONTINE_ENROLMENT_CREATED' };
  }
  if (agg === 'TONTINE_COLLECTION') {
    return { category: 'BUSINESS', eventType: 'TONTINE_COLLECTION_RECORDED' };
  }
  if (agg === 'TONTINE_DELIVERY') {
    return { category: 'BUSINESS', eventType: 'TONTINE_DELIVERY_CREATED' };
  }
  if (agg === 'TONTINE_SOCIETY_SHARE') {
    return { category: 'BUSINESS', eventType: 'TONTINE_SOCIETY_SHARE_ADJUSTED' };
  }
  return null;
}
