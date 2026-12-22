# Espace client mobile — dispositions maquette

Date : 2026-12-22. Branche `feat/customer-space-desktop-redesign`.

## Intention

Poursuivre la refonte sur téléphone et web &lt; 1024 px :

- La **structure** des maquettes est la composition générale (connexion, Accueil, Tontine, cotisation, détail crédit, profil, onglets).
- Les **couleurs** restent celles de la charte (`--elyk-*`).
- Les **fonctionnalités déjà livrées** restent : téléphone → PIN ou SMS, crédit, **Payer**, packs, panier crédit, visibilité des prix, renouvellement 2027.
- Les écrans sans maquette (catalogue, panier, paiement crédit, notifications, adhésion, dossier, suivi) reprennent le même niveau de design.

Après connexion mobile sans `returnUrl` : `/home`.

Onglets : **Accueil**, **Tableau**, **Tontine**, **Crédits**, **Profil**. Le catalogue s’ouvre depuis l’accueil ou la recherche.

## Cas qui faussent l’opération

| Fait observable | Source unique | Interdit |
|-----------------|---------------|----------|
| Crédit restant / prochaine échéance | `dashboard` | Inventer un plafond |
| **Payer** | `nextPaymentCreditId` + montant + n° de mise | Afficher Payer sans identifiant |
| Cotisation tontine | `totalContribution` / `availableContribution` / `dailyStake` | Objectif annuel absent de l’API |
| Grille des mises | `recoveries` + `installmentCount` | Inventer un calendrier de jours |
| Total panier | `CartService.totalAmount` | Recalculer un autre total |
| Prix unitaires | `*appIfUnitPrice` | Afficher un prix masqué |
| Commande / paiement | Mêmes payloads | Livraison à domicile, comptant panier, édition profil, SMS prefs |

## Hors périmètre

- Livraison à domicile, paiement comptant, édition du profil, préférences SMS.
- Libellés propres à une entreprise dans les onglets (ex. nom de tontine figé).
- Couleurs Amenouveve figées dans le SCSS.
