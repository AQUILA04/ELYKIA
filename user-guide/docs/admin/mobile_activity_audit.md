# Journal mobile terrain (Audit)

Cet écran permet aux administrateurs et auditeurs disposant de la permission **`ROLE_AUDIT`** de suivre l’activité des **commerciaux (`PROMOTER`)** et des **chefs de recouvrement (`RECOVERY_MANAGER`)** sur l’application mobile terrain, y compris pour les opérations réalisées **hors ligne**.

## 1. Accéder au journal mobile terrain

1. Ouvrez le module **Administration** dans la barre des modules à gauche.
2. Dans la section **Accès & Audit** du menu à droite, cliquez sur **Audit mobile terrain** (`/audit/mobile`).
3. L’écran s’ouvre avec les événements des **7 derniers jours** par défaut (horodatage en **GMT**).

> **Cloisonnement multi-agence** : un auditeur rattaché à une agence ne consulte que les événements des agents de son agence. Un profil global voit l’ensemble des agences et peut filtrer sur l’agence de travail choisie.

## 2. Indicateurs clés (KPI)

Le bandeau supérieur affiche en temps réel sur le périmètre filtré :

- **Événements** : volume total d’actions enregistrées (application mobile + validations serveur Sync v2).
- **Agents actifs** : nombre d’utilisateurs distincts (commerciaux et chefs de recouvrement).
- **Actions hors ligne** : nombre d’opérations saisies sans connexion réseau puis remontées ultérieurement.
- **Erreurs / Sync** : cumul des erreurs applicatives/HTTP et des échecs ou conflits de synchronisation.
- **Sessions terrain** : nombre de sessions d’utilisation distinctes.

## 3. Filtres et raccourcis rapides

Des boutons de raccourci permettent d’isoler en un clic :

- **Période** : *Aujourd’hui*, *24 h*, *7 j*, *30 j*.
- **Population & diagnostic** : *Commerciaux*, *Chefs recouvrement*, *Hors ligne*, *Erreurs & Sync*, *Auth en échec*.

Les filtres avancés permettent de croiser : **Agent (username)**, **Profil**, **Catégorie** (*Authentification*, *Navigation*, *Synchronisation*, *Action commerciale*, *Recouvrement (RM)*, *Erreur*), **Mode réseau** (*Hors ligne* / *En ligne*), **Source** (*App mobile* / *Serveur*), **Résultat**, **Version app**, **Appareil** et **Recherche texte** (message, écran ou UID d’entité).

## 4. Fonctionnement hors ligne & timeline de session

- Sur le terrain sans réseau, l’application mobile enregistre chaque action dans sa file SQLite locale (`mobile_activity_queue`) avec l’heure exacte de saisie (`occurred_at`) et le marqueur **Hors ligne**.
- Dès que le téléphone retrouve du réseau (ou à la fin d’une synchronisation), les événements sont transmis par lots idempotents de 50 au serveur (zéro doublon, zéro perte).
- Dans le tableau, cliquez sur **Détail** pour consulter les métadonnées assainies (les mots de passe, jetons et photos ne sont jamais stockés) ainsi que la différence entre l’**heure d’action terrain** et l’**heure de réception serveur**.
- Cliquez sur **Session** pour ouvrir la **timeline chronologique** complète de la tournée terrain de l’agent.

## 5. Export CSV et rétention

- Cliquez sur **Exporter CSV** pour télécharger jusqu’à **5 000 événements** correspondant aux filtres actifs.
- Les journaux d’activité mobile sont conservés **180 jours** puis purgés automatiquement chaque nuit.
