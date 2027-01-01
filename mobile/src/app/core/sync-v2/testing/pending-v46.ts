/**
 * Un téléphone en production au moment de la mise à jour : des fiches déjà synchronisées
 * (identifiant serveur) et une saisie en attente de chaque sorte, écrite comme l'application v46.
 */
export const COMMERCIAL = 'comm1';

export const PHOTO = {
  card: 'clients/nouveau-piece.jpg',
  profil: 'clients/nouveau-profil.jpg',
  updated: 'clients/ancien-profil.jpg'
};

/** Identifiants serveur des fiches déjà synchronisées, à adapter au serveur visé. */
export interface ServerIds {
  client: number;
  distribution: number;
  article: number;
  session: number;
  member: number;
}

export function pendingPhone(ids: ServerIds): string {
  const at = "'2026-12-30T08:00:00.000Z'";
  return `
  PRAGMA foreign_keys = OFF;
  INSERT INTO articles (id, name) VALUES ('${ids.article}', 'Article');
  INSERT INTO clients (id, firstname, lastname, commercial, isLocal, isSync, updatedPhoto, profilPhoto, createdAt)
    VALUES ('${ids.client}', 'Ancien', 'Client', '${COMMERCIAL}', 0, 1, 1, '${PHOTO.updated}', ${at});
  INSERT INTO localities (id, name, isLocal, isSync, createdAt) VALUES ('loc-1', 'Quartier neuf', 1, 0, ${at});

  INSERT INTO clients (id, firstname, lastname, phone, commercial, quarter, cardID, cardType, isLocal, isSync,
      cardPhoto, profilPhoto, address, dateOfBirth, occupation, createdAt)
    VALUES ('cli-new', 'Afi', 'Nouveau', '90112233', '${COMMERCIAL}', 'Quartier neuf', 'TG55443322', 'CNI', 1, 0,
      '${PHOTO.card}', '${PHOTO.profil}', 'Tokoin, Lome', '1990-05-15', 'Commercante', ${at});
  INSERT INTO accounts (id, accountNumber, accountBalance, status, clientId, commercialUsername, isLocal, isSync, createdAt)
    VALUES ('acc-new', 'ACC-1', 0, 'ACTIF', 'cli-new', '${COMMERCIAL}', 1, 0, ${at});

  INSERT INTO orders (id, reference, totalAmount, startDate, endDate, status, clientId, commercialId, isLocal, isSync, createdAt)
    VALUES ('ord-new', 'CMD-1', 5000, '2026-12-30', '2027-01-29', 'PENDING', 'cli-new', '${COMMERCIAL}', 1, 0, ${at});
  INSERT INTO order_items (id, orderId, articleId, quantity, unitPrice, totalPrice)
    VALUES ('oi-1', 'ord-new', '${ids.article}', 1, 5000, 5000);

  INSERT INTO distributions (id, reference, totalAmount, advance, remainingAmount, dailyPayment, startDate, endDate,
      clientId, commercialId, isLocal, isSync, createdAt)
    VALUES ('dist-new', 'VTE-1', 9000, 0, 9000, 300, '2026-12-30', '2027-01-29', 'cli-new', '${COMMERCIAL}', 1, 0, ${at});
  INSERT INTO distribution_items (id, distributionId, articleId, quantity, unitPrice, totalPrice)
    VALUES ('di-1', 'dist-new', '${ids.article}', 1, 9000, 9000);

  INSERT INTO recoveries (id, amount, paymentDate, distributionId, clientId, commercialId, isLocal, isSync, createdAt,
      reliquatGeneratedAmount, reliquatUsedAmount)
    VALUES ('rec-new', 50, '2026-12-30T09:00:00.000Z', '${ids.distribution}', '${ids.client}', '${COMMERCIAL}', 1, 0, ${at}, 100, 0);
  INSERT INTO client_reliquats (id, clientId, commercialId, totalAmount, lastRecoveryId, createdAt, updatedAt, isSync)
    VALUES ('rel-1', '${ids.client}', '${COMMERCIAL}', 100, 'rec-new', ${at}, ${at}, 0);

  INSERT INTO tontine_members (id, tontineSessionId, clientId, commercialUsername, frequency, amount, registrationDate, isLocal, isSync)
    VALUES ('tm-new', '${ids.session}', 'cli-new', '${COMMERCIAL}', 'DAILY', 200, ${at}, 1, 0);
  INSERT INTO tontine_collections (id, tontineMemberId, amount, collectionDate, commercialUsername, isLocal, isSync)
    VALUES ('tc-new', '${ids.member}', 200, '2026-12-30T10:00:00.000Z', '${COMMERCIAL}', 1, 0);
  PRAGMA foreign_keys = ON;
  `;
}
