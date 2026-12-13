import { Injectable } from '@angular/core';
import { UnitPriceVisibilityService } from './unit-price-visibility.service';
import { getTontineDeliveryStatusLabel } from '../utils/tontine-delivery-status.util';
import { computeTontineOrderBalance, tontineOrderBalanceLabels } from '../utils/tontine-order-balance.util';
import { formatPlannedDate, todayIsoDate } from '../utils/tontine-planned-date.util';
import { Printer } from '@bcyesil/capacitor-plugin-printer';
import { Distribution } from '../../models/distribution.model';
import { Client } from '../../models/client.model';
import { Article } from '../../models/article.model';
import { Recovery } from '../../models/recovery.model';
import { Order } from '../../models/order.model';
import { OrderItem } from '../../models/order-item.model';
import { generateRouteSheetHtml, TontineRouteSheet } from '../utils/tontine-route-sheet.util';

export interface PrintableDistribution {
  distribution: Distribution;
  client: Client;
  articles: Array<{
    article: Article;
    quantity: number;
    unitPrice: number;
    totalPrice: number;
  }>;
  commercial: {
    name: string;
    phone?: string;
  };
}

export interface PrintableRecovery {
  recovery: Recovery;
  distribution: Distribution;
  client: Client;
  commercial: {
    name: string;
    phone?: string;
  };
  previousRemainingAmount?: number;
  newRemainingAmount?: number;
}

type ClientNameSource = {
  fullName?: string | null;
  firstname?: string | null;
  lastname?: string | null;
};

/** Nom affiché sur les reçus (priorité fullName, sinon prénom + nom). */
export function formatClientDisplayName(client: ClientNameSource | null | undefined): string {
  if (!client) {
    return 'Client';
  }

  const fullName = client.fullName?.trim();
  if (fullName) {
    return fullName;
  }

  const fromParts = [client.firstname, client.lastname]
    .map((part) => (part == null ? '' : String(part).trim()))
    .filter((part) => part.length > 0 && part.toLowerCase() !== 'null')
    .join(' ')
    .trim();

  return fromParts || 'Client';
}

/** Soldes affichés sur le reçu de recouvrement (avant / après le paiement courant). */
export function computeRecoveryReceiptBalances(
  distribution: Distribution,
  recoveryAmount: number
): { previousRemainingAmount: number; newRemainingAmount: number } {
  const amount = recoveryAmount ?? 0;
  const remaining = distribution.remainingAmount ?? 0;
  const paid = distribution.paidAmount ?? 0;
  const total = distribution.totalAmount ?? 0;

  const expectedRemainingIfUpdated = Math.max(total - paid, 0);
  const balancesAlreadyIncludeRecovery = amount > 0
    && paid >= amount
    && Math.abs(remaining - expectedRemainingIfUpdated) < 0.01;

  if (balancesAlreadyIncludeRecovery) {
    return {
      previousRemainingAmount: remaining + amount,
      newRemainingAmount: remaining,
    };
  }

  return {
    previousRemainingAmount: remaining,
    newRemainingAmount: Math.max(remaining - amount, 0),
  };
}

export interface PrintableTontineCollection {
  collection: {
    id: string;
    amount: number;
    date: string;
  };
  member: {
    frequency: string;
    amount: number; // Expected amount
  };
  client: {
    fullName: string;
    phone?: string;
  };
  session: {
    year: number;
  };
  commercial: {
    name: string;
  };
  totalToDate: number;
  isOfflineEstimate?: boolean;
}

export interface PrintableTontineDelivery {
  delivery: {
    id: string;
    requestDate: string;
    deliveryDate?: string;
    totalAmount: number;
  };
  items: Array<{
    articleName: string;
    quantity: number;
    unitPrice: number;
    totalPrice: number;
  }>;
  client: {
    fullName?: string;
    phone?: string;
  };
  session: {
    year: number;
  };
  commercial: {
    name: string;
  };
  totalBudget: number;
  remainingBudget: number;
}

export interface PrintableOrderItem {
  articleName: string;
  quantity: number;
  unitPrice: number;
  totalPrice: number;
}

export interface PrintableOrderClient {
  fullName?: string | null;
  firstname?: string | null;
  lastname?: string | null;
  code?: string | null;
  address?: string | null;
  phone?: string | null;
}

export interface PrintableOrder {
  reference: string;
  createdAt: string;
  status: string;
  totalAmount: number;
  client: PrintableOrderClient;
  items: PrintableOrderItem[];
  commercial: {
    name: string;
  };
}

export interface PrintableTontineOrder {
  reference?: string | null;
  authenticityCode?: string | null;
  requestDate?: string | null;
  status?: string | null;
  totalAmount: number;
  clientName?: string | null;
  clientPhone?: string | null;
  commercialName?: string | null;
  items: PrintableOrderItem[];
  /** Solde net cotisé du membre : reste à payer ou reliquat imprimés sous le total. */
  netContribution?: number | null;
  /** Date de livraison prévue (AAAA-MM-JJ), facultative. */
  plannedDeliveryDate?: string | null;
}

export function formatOrderStatusLabel(status: string | null | undefined): string {
  switch (status) {
    case 'PENDING': return 'En attente';
    case 'ACCEPTED': return 'Acceptée';
    case 'DENIED': return 'Refusée';
    case 'CANCEL': return 'Annulée';
    case 'SOLD': return 'Vendue';
    default: return status || '—';
  }
}

export function buildPrintableOrder(
  order: Order,
  options?: {
    items?: OrderItem[];
    client?: PrintableOrderClient | null;
    commercialName?: string | null;
  }
): PrintableOrder {
  const sourceItems = options?.items ?? order.items ?? [];
  const client = options?.client ?? order.client ?? {};

  return {
    reference: order.reference,
    createdAt: order.createdAt,
    status: order.status,
    totalAmount: order.totalAmount ?? 0,
    client: {
      fullName: client.fullName,
      firstname: client.firstname,
      lastname: client.lastname,
      code: client.code,
      address: client.address,
      phone: client.phone
    },
    items: sourceItems.map(item => ({
      articleName: item.articleName || (item.articleId ? `Article ${item.articleId}` : 'Article'),
      quantity: item.quantity ?? 0,
      unitPrice: item.unitPrice ?? 0,
      totalPrice: item.totalPrice ?? 0
    })),
    commercial: {
      name: options?.commercialName || order.commercialId || 'N/A'
    }
  };
}

function escapeReceiptText(value: string | null | undefined): string {
  return String(value ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function formatReceiptAmount(value: number | null | undefined): string {
  const amount = typeof value === 'number' && Number.isFinite(value) ? value : 0;
  return amount.toLocaleString('fr-FR');
}

@Injectable({
  providedIn: 'root'
})
export class PrintingService {

  constructor(private unitPriceVisibility: UnitPriceVisibilityService) { }

  async printReceipt(printableDistribution: PrintableDistribution): Promise<void> {
    const qrDataUrl = await this.buildReceiptQrDataUrl(printableDistribution);
    const htmlContent = this.generateReceiptHTML(printableDistribution, qrDataUrl);
    await Printer.print({
      content: htmlContent,
      name: `recu_${printableDistribution.distribution.reference}`
    });
  }

  async printTontineRouteSheet(sheet: TontineRouteSheet): Promise<void> {
    await Printer.print({
      content: generateRouteSheetHtml(sheet),
      name: `feuille_tournee_tontine_${todayIsoDate(sheet.printedAt)}`
    });
  }

  async printRecoveryReceipt(printableRecovery: PrintableRecovery): Promise<void> {
    const htmlContent = this.generateRecoveryReceiptHTML(printableRecovery);
    await Printer.print({
      content: htmlContent,
      name: `recu_recouvrement_${printableRecovery.recovery.id}`
    });
  }

  async printTontineReceipt(data: PrintableTontineCollection): Promise<void> {
    const htmlContent = this.generateTontineReceiptHTML(data);
    await Printer.print({
      content: htmlContent,
      name: `recu_tontine_${data.collection.id}`
    });
  }

  private generateRecoveryReceiptHTML(printableRecovery: PrintableRecovery): string {
    const { recovery, distribution, client, commercial } = printableRecovery;
    const balances = computeRecoveryReceiptBalances(distribution, recovery.amount);
    const oldBalance = printableRecovery.previousRemainingAmount ?? balances.previousRemainingAmount;
    const newBalance = printableRecovery.newRemainingAmount ?? balances.newRemainingAmount;
    const reliquatUsed = recovery.reliquatUsedAmount || 0;
    const reliquatGenerated = recovery.reliquatGeneratedAmount || 0;
    const cashReceived = recovery.amount - reliquatUsed + reliquatGenerated;
    
    const uniqueId = `#EL${new Date(recovery.paymentDate).getTime().toString()}`;
    const remainingInstallments = distribution.dailyPayment > 0
      ? Math.ceil(newBalance / distribution.dailyPayment)
      : 0;

    return `
      <!DOCTYPE html>
      <html>
      <head>
        <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
        <title>Reçu de Recouvrement</title>
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; }
          @media print { @page { margin: 1mm; } }
          body {
            font-family: 'Arial', sans-serif;
            font-size: 8px;
            line-height: 1.4;
            /* SOLUTION 1: Largeur réduite. Essayez 56mm ou 55mm */
            width: 56mm;
          }
          .header, .separator, .footer { text-align: center; }
          .header { font-size: 7px; margin-bottom: 20px; }
          .separator { border-top: 1px dashed #000; margin: 10px 0; }
          .footer { margin-top: 20px; font-size: 9px; }
          .content-wrapper { margin: 0 2mm; }

          .row {
            display: flex;
            justify-content: space-between;
            margin-bottom: 5px;
          }
          /* SOLUTION 2: Forcer la valeur à ne pas être coupée */
          .row .value {
            white-space: nowrap;
            padding-left: 5px; /* Ajoute un petit espace de sécurité */
          }
          .total-row {font-size: 7px; }
        </style>
      </head>
      <body>

        <div class="header">
          AMENOUVEVE-YAVEH<br>
          RECU DE RECOUVREMENT
        </div><br>
        <p>--------------------------</p>

        <div class="separator"></div><br>

        <div class="content-wrapper">
          <div class="row">
            <span>Date:</span>
            <span class="value">${new Date(recovery.paymentDate).toLocaleString('fr-FR')}</span>
          </div>
         <div style="margin-bottom: 10px;">
            CLIENT:<br>
            ${formatClientDisplayName(client)}<br>
            ${client.phone || ''}
          </div>
          <div style="margin-bottom: 10px;">
            COMMERCIAL:      ${commercial.name}
          </div>
          <div class="row">
            <span>Credit Ref:</span>
            <span class="value">${distribution.reference}</span>
          </div>
        </div>

        <div class="separator"></div>
        <p>---------------------------</p>

        <div class="content-wrapper">
          <div class="row">
            <span>Ancien Solde:</span>
            <span class="value">${oldBalance.toLocaleString('fr-FR')} FCFA</span>
          </div>
          <p>---------------------------</p>
          <div class="row total-row">
            <span>Montant Facture:</span>
            <span class="value">${recovery.amount.toLocaleString('fr-FR')} FCFA</span>
          </div>
          ${reliquatUsed > 0 ? `
          <div class="row">
            <span>Reliquat utilise:</span>
            <span class="value">-${reliquatUsed.toLocaleString('fr-FR')} FCFA</span>
          </div>` : ''}
          <div class="row">
            <span>Montant Remis (Especes):</span>
            <span class="value">${cashReceived.toLocaleString('fr-FR')} FCFA</span>
          </div>
          ${reliquatGenerated > 0 ? `
          <div class="row">
            <span>Reliquat conserve:</span>
            <span class="value">${reliquatGenerated.toLocaleString('fr-FR')} FCFA</span>
          </div>` : ''}
          <p>---------------------------</p>
          <div class="row">
            <span>Nouveau Solde:</span>
            <span class="value">${newBalance.toLocaleString('fr-FR')} FCFA</span>
          </div>
          <div class="row">
            <span>Mise journalier:</span>
            <span class="value">${(distribution.dailyPayment ?? 0).toLocaleString('fr-FR')} FCFA</span>
          </div>
          <div class="row">
            <span>Nbr. de mises restantes:</span>
            <span class="value">${remainingInstallments}</span>
          </div>
        </div><br>

        <div class="separator"></div><br>
        <p>---------------------------</p>

        <div class="footer">
          <p>Merci pour votre fidelite!</p>
          <p>AMENOUVEVE-YAVEH,</p>
          <p>votre partenaire de confiance.</p>
                  ${uniqueId}<br>
        </div>
      </body>
      </html>
    `;
  }

  private generateReceiptHTML(printableDistribution: PrintableDistribution, qrDataUrl = ''): string {
    const { distribution, client, articles, commercial } = printableDistribution;
    const uniqueId = `#EL${new Date(distribution.createdAt).getTime().toString()}`;
    const showUnitPrice = this.unitPriceVisibility.receiptSnapshot;
    const createdAt = new Date(distribution.createdAt);
    const clientCode = client.code?.trim();

    const articlesHTML = articles.map(item => `
      <div class="article-item">
        <div class="article-name">${escapeReceiptText(item.article.commercialName || item.article.name)}</div>
        <div class="row article-details">
          ${showUnitPrice
            ? `<span>${item.quantity} x ${formatReceiptAmount(item.unitPrice)}</span><span class="value">${formatReceiptAmount(item.totalPrice)} F</span>`
            : `<span>Qté ${item.quantity}</span>`}
        </div>
      </div>
    `).join('');

    return `
      <!DOCTYPE html>
      <html>
      <head>
        <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
        <title>Recu d'Achat (Credit)</title>
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; color: #000; }
          @media print { @page { margin: 1mm; } }
          body {
            font-family: 'Courier New', Courier, monospace;
            font-size: 11px;
            font-weight: bold;
            line-height: 1.35;
            width: 56mm;
          }
          .header { text-align: center; font-size: 13px; margin-bottom: 8px; }
          .header .shop { font-size: 14px; }
          .separator { border-top: 1px dashed #000; margin: 8px 0; }
          .content-wrapper { margin: 0 2mm; }
          .row { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 4px; }
          .row .value { white-space: nowrap; padding-left: 6px; text-align: right; }
          .block { margin-bottom: 6px; word-wrap: break-word; }
          .block .label { font-size: 10px; }
          .block .big { font-size: 12px; }
          .article-item { margin-bottom: 8px; }
          .article-name { font-size: 12px; word-wrap: break-word; }
          .article-details { font-size: 11px; padding-left: 8px; }
          .total-box { border: 2px solid #000; padding: 4px 5px; margin: 8px 0; }
          .total-box .row { font-size: 13px; margin-bottom: 2px; }
          .total-box .row.sub { font-size: 12px; }
          .footer { text-align: center; margin-top: 8px; font-size: 11px; }
          .qr { text-align: center; margin: 8px 0 4px; }
          .qr img { width: 30mm; height: 30mm; }
        </style>
      </head>
      <body>
        <div class="header">
          <div class="shop">AMENOUVEVE-YAVEH</div>
          RECU D'ACHAT (Credit)
        </div>
        <div class="separator"></div>

        <div class="content-wrapper">
          <div class="row"><span>Ref:</span><span class="value">${escapeReceiptText(distribution.reference || 'N/A')}</span></div>
          <div class="row"><span>Date:</span><span class="value">${createdAt.toLocaleDateString('fr-FR')}</span></div>
          <div class="row"><span>Heure:</span><span class="value">${createdAt.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}</span></div>
        </div>

        <div class="separator"></div>
        <div class="content-wrapper">
          <div class="block">
            <div class="label">CLIENT:</div>
            <div class="big">
              ${clientCode ? `${escapeReceiptText(clientCode)}<br>` : ''}
              ${escapeReceiptText(formatClientDisplayName(client))}<br>
              ${client.address ? `${escapeReceiptText(client.address)}<br>` : ''}
              ${escapeReceiptText(client.phone || '')}
            </div>
          </div>
          <div class="block">
            <div class="label">COMMERCIAL:</div>
            <div class="big">${escapeReceiptText(commercial.name)}</div>
          </div>
        </div>

        <div class="separator"></div>
        <div class="content-wrapper">
          <div class="block label">ARTICLES:</div>
          ${articlesHTML}
        </div>

        <div class="total-box">
          <div class="row"><span>TOTAL:</span><span class="value">${formatReceiptAmount(distribution.totalAmount)} F</span></div>
          <div class="row sub"><span>AVANCE:</span><span class="value">${formatReceiptAmount(distribution.advance || 0)} F</span></div>
          <div class="row"><span>SOLDE:</span><span class="value">${formatReceiptAmount(distribution.remainingAmount || 0)} F</span></div>
          <div class="row sub"><span>MISE/JOUR:</span><span class="value">${formatReceiptAmount(distribution.dailyPayment)} F</span></div>
        </div>

        ${qrDataUrl ? `<div class="qr"><img src="${qrDataUrl}" alt="QR" /></div>` : ''}

        <div class="separator"></div>
        <div class="footer">
          <p>Merci pour votre confiance!</p>
          <p>Payez regulierement vos mises</p>
          <p>AMENOUVEVE-YAVEH</p>
          <p>${uniqueId}</p>
        </div>
      </body>
      </html>
    `;
  }

  private async buildReceiptQrDataUrl(printable: PrintableDistribution): Promise<string> {
    try {
      const { distribution, client } = printable;
      const payload = JSON.stringify({
        type: 'Distribution',
        distributionId: distribution.id,
        reference: distribution.reference,
        clientId: client.id,
        clientName: formatClientDisplayName(client),
        totalAmount: distribution.totalAmount,
        advance: distribution.advance,
        remainingAmount: distribution.remainingAmount,
        dailyPayment: distribution.dailyPayment,
        date: distribution.createdAt
      });
      // @ts-ignore qrcode n'a pas de typage ; dépendance d'angularx-qrcode
      const qrModule: any = await import('qrcode');
      const toDataURL = qrModule.toDataURL ?? qrModule.default?.toDataURL;
      return await toDataURL(payload, { errorCorrectionLevel: 'M', margin: 1, width: 240 });
    } catch {
      return '';
    }
  }

  private generateTontineReceiptHTML(data: PrintableTontineCollection): string {
    const { collection, member, client, session, commercial, totalToDate } = data;
    const uniqueId = `#TON${new Date(collection.date).getTime().toString().slice(-6)}`;
    const collectionDate = new Date(collection.date);

    return `
      <!DOCTYPE html>
      <html>
      <head>
        <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
        <title>Reçu Tontine</title>
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; }
          @media print { @page { margin: 1mm; } }
          body {
            font-family: 'Arial', sans-serif;
            font-size: 8px;
            line-height: 1.4;
            width: 56mm;
          }
          .header, .separator, .footer { text-align: center; }
          .header { font-size: 9px; font-weight: bold; margin-bottom: 10px; }
          .separator { border-top: 1px dashed #000; margin: 8px 0; }
          .footer { margin-top: 15px; font-size: 8px; }
          .content-wrapper { margin: 0 2mm; }

          .row {
            display: flex;
            justify-content: space-between;
            margin-bottom: 4px;
          }
          .row .value {
            white-space: nowrap;
            padding-left: 5px;
            font-weight: bold;
          }
          .amount-box {
            border: 1px solid #000;
            padding: 5px;
            margin: 10px 0;
            text-align: center;
          }
          .amount-label { font-size: 7px; }
          .amount-value { font-size: 12px; font-weight: bold; }
          .total-row { font-weight: bold; margin-top: 5px; }
        </style>
      </head>
      <body>

        <div class="header">
          AMENOUVEVE-YAVEH<br>
          RECU TONTINE
        </div>
        <div style="text-align: center; font-size: 7px;">
          Session ${session.year}
        </div>
        
        <div class="separator"></div>

        <div class="content-wrapper">
          <div class="row">
            <span>Date:</span>
            <span class="value">${collectionDate.toLocaleDateString('fr-FR')}</span>
          </div>
          <div class="row">
            <span>Heure:</span>
            <span class="value">${collectionDate.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })}</span>
          </div>
          
          <div style="margin: 8px 0;">
            <strong>CLIENT:</strong><br>
            ${formatClientDisplayName(client)}<br>
            ${client.phone || ''}
          </div>

          <div class="row">
            <span>Fréquence:</span>
            <span class="value">${member.frequency || 'N/A'}</span>
          </div>
          <div class="row">
            <span>Commercial:</span>
            <span class="value">${commercial.name}</span>
          </div>
        </div>

        <div class="separator"></div>

        <div class="content-wrapper">
          <div class="amount-box">
            <div class="amount-label">MONTANT VERSE</div>
            <div class="amount-value">${collection.amount.toLocaleString('fr-FR')} FCFA</div>
          </div>

          <div class="row total-row">
            <span>SOLDE DISPONIBLE:</span>
            <span class="value">${totalToDate.toLocaleString('fr-FR')} FCFA</span>
          </div>
          
          <div class="row">
            <span>Mise attendue:</span>
            <span class="value">${(member.amount || 0).toLocaleString('fr-FR')} FCFA</span>
          </div>
        </div>

        <div class="separator"></div>

        <div class="footer">
          <p>Merci pour votre confiance!</p>
          <p>Conservez ce reçu précieusement.</p>
          <br>
          <p>${uniqueId}</p>
        </div>
      </body>
      </html>
    `;
  }

  async printTontineDeliveryReceipt(data: PrintableTontineDelivery): Promise<void> {
    const htmlContent = this.generateTontineDeliveryReceiptHTML(data);
    await Printer.print({
      content: htmlContent,
      name: `recu_livraison_tontine_${data.delivery.id}`
    });
  }

  private generateTontineDeliveryReceiptHTML(data: PrintableTontineDelivery): string {
    const { delivery, items, client, session, commercial, totalBudget, remainingBudget } = data;
    const deliveryDateStr = delivery.deliveryDate || delivery.requestDate;
    const uniqueId = `#LIV${new Date(deliveryDateStr).getTime().toString().slice(-6)}`;
    const deliveryDate = new Date(deliveryDateStr);

    const itemsHTML = items.map(item => `
      <div style="margin-bottom: 6px; padding: 4px; border-left: 2px solid #000;">
        <div style="display: flex; justify-content: space-between; font-weight: bold;">
          <span>${item.articleName}</span>
          <span>x${item.quantity}</span>
        </div>
        ${this.unitPriceVisibility.receiptSnapshot ? `<div style="display: flex; justify-content: space-between; font-size: 11px; margin-top: 2px;">
          <span>${item.unitPrice.toLocaleString('fr-FR')} FCFA/u</span>
          <span style="font-weight: bold;">${item.totalPrice.toLocaleString('fr-FR')} FCFA</span>
        </div>` : ''}
      </div>
    `).join('');

    return `
      <!DOCTYPE html>
      <html>
      <head>
        <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
        <title>Reçu Livraison Tontine</title>
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; color: #000; }
          @media print { @page { margin: 1mm; } }
          body {
            font-family: 'Courier New', Courier, monospace;
            font-size: 11px;
            font-weight: bold;
            line-height: 1.35;
            width: 56mm;
          }
          .header, .separator, .footer { text-align: center; }
          .header { font-size: 13px; font-weight: bold; margin-bottom: 10px; }
          .separator { border-top: 1px dashed #000; margin: 8px 0; }
          .footer { margin-top: 15px; font-size: 8px; }
          .content-wrapper { margin: 0 2mm; }

          .row {
            display: flex;
            justify-content: space-between;
            margin-bottom: 4px;
          }
          .row .value {
            white-space: nowrap;
            padding-left: 5px;
            font-weight: bold;
          }
          .total-box {
            border: 2px solid #000;
            padding: 6px;
            margin: 10px 0;
            text-align: center;
          }
          .total-label { font-size: 11px; }
          .total-value { font-size: 15px; font-weight: bold; }
          .budget-row { 
            display: flex; 
            justify-content: space-between; 
            padding: 3px 0;
            border-bottom: 1px dashed #000;
          }
          .budget-row.highlight {
            font-weight: bold;
            border-top: 1px solid #000;
            padding-top: 5px;
            margin-top: 5px;
          }
        </style>
      </head>
      <body>

        <div class="header">
          AMENOUVEVE-YAVEH<br>
          RECU DE LIVRAISON<br>
          TONTINE FIN D'ANNEE
        </div>
        <div style="text-align: center; font-size: 11px;">
          Session ${session.year}
        </div>
        
        <div class="separator"></div>

        <div class="content-wrapper">
          <div class="row">
            <span>Date livraison:</span>
            <span class="value">${deliveryDate.toLocaleDateString('fr-FR')}</span>
          </div>
          
          <div style="margin: 8px 0;">
            <strong>BENEFICIAIRE:</strong><br>
            ${formatClientDisplayName(client)}<br>
            ${client.phone || ''}
          </div>

          <div class="row">
            <span>Commercial:</span>
            <span class="value">${commercial.name}</span>
          </div>
        </div>

        <div class="separator"></div>

        <div class="content-wrapper">
          <div style="font-weight: bold; margin-bottom: 6px; text-align: center;">
            ARTICLES LIVRES
          </div>
          ${itemsHTML}
        </div>

        <div class="separator"></div>

        <div class="content-wrapper">
          <div style="padding: 6px; margin-bottom: 8px;">
            <div class="budget-row">
              <span>Total cotise (net):</span>
              <span>${totalBudget.toLocaleString('fr-FR')} FCFA</span>
            </div>
            <div class="budget-row">
              <span>Total utilise:</span>
              <span>${delivery.totalAmount.toLocaleString('fr-FR')} FCFA</span>
            </div>
            <div class="budget-row highlight">
              <span>Total restant:</span>
              <span>${remainingBudget.toLocaleString('fr-FR')} FCFA</span>
            </div>
          </div>

          <div class="total-box">
            <div class="total-label">VALEUR TOTALE</div>
            <div class="total-value">${delivery.totalAmount.toLocaleString('fr-FR')} FCFA</div>
          </div>
        </div>

        <div class="separator"></div>

        <div class="footer">
          <p>Merci pour votre confiance!</p>
          <p>Bonne fin d'annee!</p>
          <br>
          <p>${uniqueId}</p>
        </div>
      </body>
      </html>
    `;
  }

  async printOrderReceipt(printableOrder: PrintableOrder): Promise<void> {
    const htmlContent = this.generateOrderReceiptHTML(printableOrder);
    const reference = printableOrder.reference || 'commande';
    await Printer.print({
      content: htmlContent,
      name: `recu_commande_${reference}`
    });
  }

  private generateOrderReceiptHTML(printableOrder: PrintableOrder): string {
    const { client, items, commercial } = printableOrder;
    const createdAt = new Date(printableOrder.createdAt);
    const hasDate = !Number.isNaN(createdAt.getTime());
    const dateLabel = hasDate ? createdAt.toLocaleDateString('fr-FR') : (printableOrder.createdAt || 'N/A');
    const timeLabel = hasDate
      ? createdAt.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })
      : '';
    const uniqueId = `#CMD${hasDate ? createdAt.getTime().toString() : Date.now().toString()}`;
    const showUnitPrice = this.unitPriceVisibility.snapshot;
    const clientCode = client.code?.trim();

    const itemsHTML = items.map(item => `
      <div class="article-item">
        <div class="article-name">${escapeReceiptText(item.articleName || 'Article')}</div>
        <div class="row article-details">
          ${showUnitPrice
            ? `<span>${item.quantity} x ${formatReceiptAmount(item.unitPrice)}</span><span class="article-total">${formatReceiptAmount(item.totalPrice)} FCFA</span>`
            : `<span>Qté ${item.quantity}</span>`}
        </div>
      </div>
    `).join('');

    return `
      <!DOCTYPE html>
      <html>
      <head>
        <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
        <title>Recu de Commande</title>
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; }
          @media print { @page { margin: 1mm; } }
          body {
            font-family: 'Arial', sans-serif;
            font-size: 6px;
            line-height: 1.4;
            width: 56mm;
          }
          .header, .separator, .footer { text-align: center; }
          .header { font-size: 7px; margin-bottom: 20px; }
          .separator { border-top: 1px dashed #000; margin: 10px 0; }
          .footer { margin-top: 20px; font-size: 8px; }
          .content-wrapper { margin: 0 2mm; }
          .row {
            display: flex;
            justify-content: space-between;
            margin-bottom: 5px;
          }
          .row .value {
            white-space: nowrap;
            padding-left: 5px;
          }
          .article-item { margin-bottom: 8px; }
          .article-name { margin-bottom: 2px; }
          .article-details { font-size: 6px; color: #333; }
        </style>
      </head>
      <body>
        <div class="header">
          AMENOUVEVE-YAVEH<br>
          RECU DE COMMANDE
        </div>
        <p>----------------------------</p>
        <div class="separator"></div>

        <div class="content-wrapper">
          <div class="row">
            <span>Reference:</span>
            <span class="value">${escapeReceiptText(printableOrder.reference || 'N/A')}</span>
          </div>
          <div class="row">
            <span>Date:</span>
            <span class="value">${escapeReceiptText(dateLabel)}</span>
          </div>
          <div class="row">
            <span>Heure:</span>
            <span class="value">${escapeReceiptText(timeLabel)}</span>
          </div>
          <div class="row">
            <span>Statut:</span>
            <span class="value">${escapeReceiptText(formatOrderStatusLabel(printableOrder.status))}</span>
          </div>
        </div>

        <div class="separator"></div>
        <div class="content-wrapper">
          <div style="margin-bottom: 10px;">
            CLIENT:<br>
            ${clientCode ? `${escapeReceiptText(clientCode)}<br>` : ''}
            ${escapeReceiptText(formatClientDisplayName(client))}<br>
            ${escapeReceiptText(client.address || '')}<br>
            ${escapeReceiptText(client.phone || '')}
          </div>
          <div style="margin-bottom: 10px;">
            COMMERCIAL: ${escapeReceiptText(commercial.name || 'N/A')}
          </div>
        </div>
        <div class="separator"></div>

        <div class="content-wrapper">
          <div style="margin-bottom: 10px;">ARTICLES:</div>
          ${itemsHTML || '<div>Aucun article</div>'}
        </div>

        <div class="separator"></div>
        <p>----------------------------</p>

        <div class="content-wrapper">
          <div class="row total-row">
            <span>TOTAL:</span>
            <span class="value">${formatReceiptAmount(printableOrder.totalAmount)} FCFA</span>
          </div>
        </div>
        <p>----------------------------</p>

        <div class="separator"></div>
        <div class="footer">
          <p>Merci pour votre confiance!</p>
          !!!AMENOUVEVE-YAHVE!!!<br>
          <p>${uniqueId}</p>
        </div>
      </body>
      </html>
    `;
  }

  async printTontineOrderReceipt(order: PrintableTontineOrder): Promise<void> {
    const htmlContent = this.generateTontineOrderReceiptHTML(order);
    const reference = order.reference || 'commande-tontine';
    await Printer.print({
      content: htmlContent,
      name: `recu_commande_tontine_${reference}`
    });
  }

  /** Soldes du ticket : solde net, montant, reste à payer ou reliquat (total seul si le solde est inconnu). */
  private tontineOrderBalanceRowsHTML(order: PrintableTontineOrder): string {
    if (order.netContribution === null || order.netContribution === undefined) {
      return `<div class="row big"><span>TOTAL:</span><span class="value">${formatReceiptAmount(order.totalAmount)} F</span></div>`;
    }
    const balance = computeTontineOrderBalance(order.netContribution, order.totalAmount);
    // Le ticket thermique s'imprime sans accents, comme ses autres libellés.
    const ascii = (text: string) => text.normalize('NFD').replace(/[\u0300-\u036f]/g, '');
    const raw = tontineOrderBalanceLabels(order.status === 'DELIVERED');
    const labels = { net: ascii(raw.net), total: ascii(raw.total), due: ascii(raw.due), refundable: ascii(raw.refundable) };
    const last = balance.amountDue > 0
      ? `<div class="row big"><span>${escapeReceiptText(labels.due).toUpperCase()}:</span><span class="value">${formatReceiptAmount(balance.amountDue)} F</span></div>`
      : `<div class="row big"><span>${escapeReceiptText(labels.refundable).toUpperCase()}:</span><span class="value">${formatReceiptAmount(balance.refundableBalance)} F</span></div>`;
    return `
          <div class="row"><span>${escapeReceiptText(labels.net)}:</span><span class="value">${formatReceiptAmount(balance.netContribution)} F</span></div>
          <div class="row"><span>${escapeReceiptText(labels.total)}:</span><span class="value">${formatReceiptAmount(balance.orderTotal)} F</span></div>
          ${last}`;
  }

  private generateTontineOrderReceiptHTML(order: PrintableTontineOrder): string {
    const createdAt = order.requestDate ? new Date(order.requestDate) : new Date('');
    const hasDate = !Number.isNaN(createdAt.getTime());
    const dateLabel = hasDate ? createdAt.toLocaleDateString('fr-FR') : (order.requestDate || 'N/A');
    const timeLabel = hasDate
      ? createdAt.toLocaleTimeString('fr-FR', { hour: '2-digit', minute: '2-digit' })
      : '';
    // Paramètre SHOW_RECEIPT_UNIT_PRICE : désactivé, seul le total est imprimé.
    const showUnitPrice = this.unitPriceVisibility.receiptSnapshot;
    const itemsHTML = (order.items || []).map(item => `
      <div class="article-item">
        <div class="article-name">${escapeReceiptText(item.articleName || 'Article')}</div>
        <div class="row article-details">
          ${showUnitPrice
            ? `<span>${item.quantity} x ${formatReceiptAmount(item.unitPrice)}</span><span class="value">${formatReceiptAmount(item.totalPrice)} F</span>`
            : `<span>Qté ${item.quantity}</span>`}
        </div>
      </div>
    `).join('');
    const code = order.authenticityCode || '';

    return `
      <!DOCTYPE html>
      <html>
      <head>
        <meta http-equiv="Content-Type" content="text/html; charset=utf-8" />
        <title>Recu de commande tontine</title>
        <style>
          * { box-sizing: border-box; margin: 0; padding: 0; color: #000; }
          @media print { @page { margin: 1mm; } }
          body { font-family: 'Courier New', Courier, monospace; font-size: 11px; font-weight: bold; line-height: 1.35; width: 56mm; }
          .header { text-align: center; font-size: 13px; margin-bottom: 8px; }
          .header .shop { font-size: 14px; }
          .separator { border-top: 1px dashed #000; margin: 8px 0; }
          .footer { text-align: center; margin-top: 8px; font-size: 11px; }
          .content-wrapper { margin: 0 2mm; }
          .row { display: flex; justify-content: space-between; align-items: baseline; margin-bottom: 4px; word-wrap: break-word; }
          .row .value { white-space: nowrap; padding-left: 6px; text-align: right; }
          .row.big { font-size: 13px; }
          .block { margin-bottom: 6px; word-wrap: break-word; }
          .block .label { font-size: 10px; }
          .block .big { font-size: 12px; }
          .article-item { margin-bottom: 8px; }
          .article-name { font-size: 12px; word-wrap: break-word; }
          .article-details { padding-left: 8px; }
          .total-box { border: 2px solid #000; padding: 4px 5px; margin: 8px 0; }
          .total-box .row { margin-bottom: 2px; }
          .auth-corner { text-align: right; margin-top: 8px; font-size: 9px; line-height: 1.3; }
          .auth-code { font-size: 10px; letter-spacing: 0.5px; }
        </style>
      </head>
      <body>
        <div class="header">
          <div class="shop">AMENOUVEVE-YAVEH</div>
          RECU DE COMMANDE TONTINE
        </div>
        <div class="separator"></div>
        <div class="content-wrapper">
          <div class="row"><span>Ref:</span><span class="value">${escapeReceiptText(order.reference || 'N/A')}</span></div>
          <div class="row"><span>Date:</span><span class="value">${escapeReceiptText(dateLabel)}</span></div>
          <div class="row"><span>Heure:</span><span class="value">${escapeReceiptText(timeLabel)}</span></div>
          <div class="row"><span>Statut:</span><span class="value">${escapeReceiptText(getTontineDeliveryStatusLabel(order.status))}</span></div>
          ${order.plannedDeliveryDate ? `<div class="row"><span>Livraison prevue:</span><span class="value">${escapeReceiptText(formatPlannedDate(order.plannedDeliveryDate))}</span></div>` : ''}
        </div>
        <div class="separator"></div>
        <div class="content-wrapper">
          <div class="block">
            <div class="label">MEMBRE:</div>
            <div class="big">${escapeReceiptText(order.clientName || 'Client')}<br>${escapeReceiptText(order.clientPhone || '')}</div>
          </div>
          <div class="block">
            <div class="label">COMMERCIAL:</div>
            <div class="big">${escapeReceiptText(order.commercialName || 'N/A')}</div>
          </div>
        </div>
        <div class="separator"></div>
        <div class="content-wrapper">
          <div class="block label">ARTICLES:</div>
          ${itemsHTML || '<div>Aucun article</div>'}
        </div>
        <div class="total-box">
          ${this.tontineOrderBalanceRowsHTML(order)}
        </div>
        <div class="separator"></div>
        <div class="footer">
          <p>Merci pour votre confiance</p>
        </div>
        ${code ? `<div class="auth-corner"><div class="auth-code">${escapeReceiptText(code)}</div>verif. recu Elykia</div>` : ''}
      </body>
      </html>
    `;
  }
}
