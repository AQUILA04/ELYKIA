import { CustomerOrderStatus } from '../models/customer.model';

interface OrderStatusText {
  label: string;
  /** Étape telle qu'elle apparaît dans le suivi. */
  step: string;
  /** Ce que le client doit attendre ensuite. */
  next: string;
  chip: string;
}

const TEXTS: Record<CustomerOrderStatus, OrderStatusText> = {
  PENDING: {
    label: 'En attente', step: 'Commande envoyée', chip: 'elyk-chip--gold',
    next: "L'agence doit valider votre commande.",
  },
  ACCEPTED: {
    label: 'Acceptée', step: "Acceptée par l'agence", chip: 'elyk-chip--navy',
    next: 'Vos articles sont en préparation.',
  },
  READY: {
    label: 'Prête', step: 'Prête chez votre commercial', chip: 'elyk-chip--navy',
    next: 'Votre commercial va vous livrer.',
  },
  SOLD: {
    label: 'Livrée', step: 'Livrée', chip: 'elyk-chip--success',
    next: 'Le crédit a démarré : suivez vos mises dans « Mes achats ».',
  },
  DENIED: {
    label: 'Refusée', step: "Refusée par l'agence", chip: 'elyk-chip--danger',
    next: 'Contactez votre agence pour en connaître la raison.',
  },
  CANCEL: {
    label: 'Annulée', step: 'Annulée', chip: 'elyk-chip--danger',
    next: 'Cette commande ne sera pas livrée.',
  },
};

export function orderStatusText(status: CustomerOrderStatus): OrderStatusText {
  return TEXTS[status] ?? { label: status, step: status, next: '', chip: 'elyk-chip--gold' };
}
