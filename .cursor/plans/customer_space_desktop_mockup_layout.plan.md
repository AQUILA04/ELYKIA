# Espace client desktop — dispositions maquette

Date : 2026-12-22. Branche `feat/customer-space-desktop-redesign`.

## Intention

Poursuivre la refonte desktop (≥ 1024 px, web uniquement) :

- La **structure** des maquettes est la composition générale de toutes les entreprises (coque, Accueil, Tableau de bord, Tontine, Achats, Profil, Support, Panier).
- Les **couleurs** restent celles de la charte (`--elyk-*` hydratés depuis `company_profile` / pack). Amenouveve-yaveh n’est pas codé en dur dans les layouts.
- Les **fonctionnalités déjà livrées** restent : téléphone → PIN/OTP, crédit, **Payer**, packs tontine, panier crédit, visibilité des prix unitaires, renouvellement 2027, adhésions si le drapeau est ouvert.

Le mobile (onglets) ne change pas.

## Écrans

| Maquette | Route | Données réelles |
|----------|--------|-----------------|
| Accueil | `/home` (desktop) | Pack (bandeau, cartes), tableau de bord, cotisations tontine |
| Tableau de bord | `/dashboard` | `GET /dashboard` + cotisations tontine |
| Tontine | `/tontines` | Session, cotisations, packs publiés |
| Achats à crédit | `/purchases` | Liste des achats + prochaine échéance du tableau de bord |
| Cotisation | `/tontines/:id/payment` | Parcours Mobile Money déjà en place |
| Profil | `/profile` | Session (nom, téléphone, n° membre) |
| Aide & Support | `/support` | Téléphone, adresse, e-mail de la charte |
| Panier | `/cart` | Lignes panier, type de crédit si adhésions |

Après connexion desktop sans `returnUrl` : `/home`. Mobile : `/dashboard`.

## Cas qui faussent l’opération

| Fait observable | Source unique | Interdit |
|-----------------|---------------|----------|
| Crédit restant affiché | `dashboard.totalRemainingAmount` ou somme `purchase.remainingAmount` des achats listés | Inventer un plafond ou un reste |
| Prochaine échéance | `dashboard.nextPaymentAmount` / `nextPaymentDate` / `nextPaymentCreditId` | Afficher un **Payer** sans identifiant de crédit |
| Cotisation tontine | `totalContribution` / `availableContribution` du membre | Afficher un objectif annuel absent de l’API |
| Total panier | `CartService.totalAmount` | Recalculer un autre total à l’écran |
| Prix unitaires | Directive `*appIfUnitPrice` | Afficher un prix masqué |
| Commande / cotisation / paiement | Mêmes boutons et mêmes payloads qu’avant | Nouveau mode de règlement ou de livraison non servi par l’API |
| Compte PENDING / DORMANT / ARCHIVED | Bandeaux et blocages déjà en place | Masquer le renouvellement ou autoriser une nouvelle commande |

## Hors périmètre

- Livraison à domicile, paiement comptant panier, édition du profil, préférences SMS, envoi d’un message support vers un backend inexistant.
- Couleurs Amenouveve figées dans le SCSS de layout.
