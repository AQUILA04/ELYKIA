# Guide Administrateur

Ce guide accompagne les administrateurs de l’application. Les écrans d’administration sont regroupés sous le menu **Administration**, placé en dernier dans le menu latéral.

<!-- CAPTURE À INSÉRER : Menu latéral avec le menu Administration déplié (Audit, Utilisateurs, Sécurité). -->

## Le menu Administration

1. Dans le menu latéral, descendez jusqu’au dernier menu et cliquez sur **Administration**.
2. Les sous-menus se déplient :
   - **Entreprise & Charte** : personnalise les informations de l’entreprise, le logo et les couleurs de la charte graphique (réservé à `ROLE_ADMIN`).
   - **Audit espace client** : ouvre le **Journal espace client** (`/audit`).
   - **Audit mobile terrain** : ouvre le **Journal mobile terrain** (`/audit/mobile`) pour suivre les actions des commerciaux et chefs de recouvrement.
   - **Utilisateurs** : ouvre la liste des comptes utilisateurs de l’application.
   - **Sécurité** : cliquez dessus pour afficher **Profils** et **Permissions**.
3. Cliquez à nouveau sur **Administration** pour replier le menu.

| Sous-menu | Écran | Finalité |
|---|---|---|
| Entreprise & Charte | Entreprise & Charte graphique | Configurer le nom de l’entreprise, le logo et la palette de couleurs de la plateforme. |
| Audit espace client | Journal espace client | Analyser les connexions, parcours, paiements et erreurs de l’espace client. |
| Audit mobile terrain | Journal mobile terrain | Suivre les saisies hors ligne et en ligne des commerciaux et chefs de recouvrement, les synchronisations et la timeline de session. |
| Utilisateurs | Liste des utilisateurs | Créer, consulter, modifier, activer ou désactiver et supprimer les comptes ; la fiche utilisateur affiche le lien direct vers le **dossier personnel** (`/equipe/personnel`) ainsi que le statut RH (`Actif`, `Suspendu`, `Sorti`). Si le compte est lié à une connexion SSO, la fiche propose **Retirer le lien OAuth2**. Une nouvelle connexion SSO recrée ensuite le lien. |
| Sécurité > Profils | Liste des Profils | Créer, modifier ou supprimer les profils d’utilisateur. |
| Sécurité > Permissions | Liste des Permissions | Créer ou supprimer les permissions. |

Consultez les pages suivantes selon la tâche à accomplir :

- [Entreprise & Charte graphique](company_branding.md) pour personnaliser l’identité, le logo et la charte de couleurs de l’entreprise.
- [Journal espace client (Audit)](customer_activity_audit.md) pour consulter les actions, erreurs et parcours de l’espace client.
- [Journal mobile terrain (Audit)](mobile_activity_audit.md) pour suivre les actions hors ligne et en ligne des commerciaux et chefs de recouvrement.
- [Annulation de ventes](sale_cancellation.md) pour annuler une ou plusieurs ventes à crédit d’un commercial (menu **Ventes > Annulation Ventes**).
- [Annulation d'une dépense](expense_cancellation.md) pour retirer une ou plusieurs dépenses qui ne sont pas encore dans une remise.
- [Annulation d'un versement](cash_deposit_cancellation.md) pour annuler un versement espèce du rapport journalier.
- [Date d'adhésion d'un membre de tontine](tontine_adhesion_date.md) pour rattacher un membre à son vrai jour de début et saisir les cotisations depuis cette date.
- [Annuler les collectes d'un commercial](tontine_annulation_commercial.md) pour retirer les collectes d'un seul commercial sur la session annuelle, en conservant celles des autres.
