---
name: Variantes d'articles dans les packs tontine
overview: Un pack tontine garde son prix et sa mise. Chaque poste du pack (riz, bouillon) peut proposer plusieurs articles au même prix, avec un article par défaut. Le client ou son commercial personnalise ces postes par un bouton. Les choix sont enregistrés et affichés pendant toute l'adhésion. Sans personnalisation, le défaut s'applique.
status: Plan seulement. Aucun code tant que le plan n'est pas validé.
branch: cursor/tontine-pack-variants-plan-352d
base_branch: migration-develop
base_commit: c4019b070ca9d807e263df5d764928bcc7e8adc8
todos:
  - id: lot-1-schema-catalog
    content: Flyway V177, postes et variantes du catalogue, reprise des packs existants, API et écran Stock > Packs
    status: pending
  - id: lot-2-offer-freeze
    content: Copie figée des postes et variantes sur l'offre d'édition, prix calculé sur les articles par défaut
    status: pending
  - id: lot-3-enrollment-storage
    content: Enregistrer les choix à l'adhésion, à la demande client, au changement et à l'ajout de pack ; appliquer le défaut si rien n'est choisi
    status: pending
  - id: lot-4-order-needs
    content: Commande, besoins, substitution et lignes de livraison basés sur l'article effectivement choisi
    status: pending
  - id: lot-5-admin-ui
    content: Bouton Personnaliser et affichage des choix sur l'admin web (inscription, fiche membre)
    status: pending
  - id: lot-6-customer-ui
    content: Bouton Personnaliser et affichage des choix dans l'espace client
    status: pending
  - id: lot-7-mobile-sync
    content: SQLite v73, personnalisation hors ligne, synchro v2 des postes, variantes et choix
    status: pending
  - id: lot-8-docs
    content: Guide, index RAG, guide HTML, changelog, catalogue IA, memory-bank
    status: pending
isProject: true
---

# Variantes d'articles dans les packs tontine

> **Base vérifiée** (`migration-develop`, commit `c4019b070`, 2026-12-31) :
> Backend `2.63.0`, Flyway **`V176`**, prochaine libre **`V177`**.
> Frontend `3.42.0`. Mobile `3.19.1`, SQLite **`v72`**, prochaine libre **`v73`**.
> Espace client `0.27.9`.

## 1. Besoin

Un pack, par exemple Premium à 50 000 FCFA, contient plusieurs postes : riz, bouillon cubes, etc.

Chaque poste peut avoir des variantes au choix, **au même prix** :

- Riz : rizizia par défaut, riz thaïlandais, riz local.
- Bouillon : bouillon magie par défaut, bouillon anga, bouillon du cro.

Quand le pack est choisi, le client **ou son commercial** voit un bouton **Personnaliser** si au moins un poste a plusieurs articles. Le bouton ouvre le choix de chaque poste à variantes.

Les choix retenus sont **enregistrés** et **affichés pendant toute la durée de l'adhésion** (demande en attente, membre, commande, livraison, écrans de suivi).

Si personne n'ouvre la personnalisation, ou si un poste est laissé tel quel, **l'article par défaut** est retenu. Le pack reste choisissable sans passer par le bouton.

## 2. Ce que le code fait aujourd'hui

Une ligne de pack (`catalog_pack_item`, `tontine_pack_item`) pointe vers **un** `article_id`. L'unicité `(pack, article)` impose des articles distincts. L'adhésion enregistre seulement l'identifiant du pack (`tontine_pack_id`, `tontine_member_pack`, demande d'adhésion). La commande créée à la clôture reprend ces `article_id`. Les besoins magasin agrègent ces mêmes articles.

Les **substituts** (`article_substitute`) servent au manque de stock et gardent leur propre prix. Ils restent le circuit de rupture. Ils ne portent pas la préférence du membre.

## 3. Décisions retenues pour ce plan

Ces choix ferment le plan. Un changement de l'un d'eux change le modèle ou les écrans.

| Code | Décision |
|---|---|
| D1 | Le catalogue Stock > Packs est la source de composition. L'offre d'édition **fige** postes, défauts et variantes à sa création, comme aujourd'hui pour les articles. |
| D2 | Un poste = un libellé métier (`Riz`), une quantité, un article par défaut, et zéro ou plusieurs variantes. Le défaut fait partie de la liste des choix. |
| D3 | Toutes les variantes d'un poste ont le **même prix unitaire tontine** que l'article par défaut, pour l'agence de tarification de l'offre. Sinon l'enregistrement ou la publication est refusé. Le prix du pack, la mise et la répartition restent calculés sur les articles par défaut. |
| D4 | La personnalisation est **facultative**. Le bouton apparaît seulement si le pack a au moins un poste avec deux articles ou plus. |
| D5 | Acteurs : le client dans l'espace client, le commercial à l'inscription web et mobile. Le gestionnaire et le chef de recouvrement, qui inscrivent déjà un membre, ont le même bouton. |
| D6 | Les choix vivent sur **le pack suivi** (`tontine_member_pack`), un enregistrement par poste. Une demande d'adhésion client porte les choix jusqu'à l'acceptation. |
| D7 | Affichage pendant toute l'adhésion : fiche membre, espace client, mobile, commande et livraison. On montre le libellé du poste et l'article retenu. |
| D8 | Tant qu'aucune commande de pack n'existe, le client ou le commercial peut rouvrir **Personnaliser**. Dès qu'une commande existe, les choix restent visibles et ne se modifient plus. Une rupture de stock passe ensuite par la substitution déjà en place. |
| D9 | Changement de pack : les choix de l'ancien pack se terminent avec lui. Le nouveau pack part sur ses défauts, puis **Personnaliser** s'il a des variantes. Ajout d'un pack : même règle pour ce pack seulement. |
| D10 | Les packs déjà en base sont repris : chaque ligne actuelle devient un poste à un seul article, qui est le défaut. Aucun écran ne change pour ces packs. |
| D11 | Un poste sans variante reste une ligne simple. Le minimum de **2 postes distincts** par pack catalogue est conservé. Deux postes peuvent partager le même article par défaut seulement si leurs listes de choix restent distinctes ; le défaut du plan est d'interdire le même article par défaut sur deux postes du même pack. |
| D12 | La part société, les coûts et les marges restent invisibles au client. |

## 4. Modèle de données

Noms de code en anglais. Libellés d'écran en français.

### 4.1 Catalogue

`catalog_pack_item` devient le **poste**. Colonnes ajoutées :

- `slot_label` : libellé affiché (`Riz`). Reprise : nom de l'article actuel.
- `default_article_id` : égal à `article_id` après reprise. `article_id` reste l'article par défaut, pour ne pas casser les lecteurs actuels.

Nouvelle table `catalog_pack_item_variant` :

- `id`, `catalog_pack_item_id`, `article_id`, `article_name`, `sort_order`
- unicité `(catalog_pack_item_id, article_id)`
- le défaut est aussi une ligne de cette table, `sort_order = 0`

Une nouvelle version de pack catalogue copie postes et variantes, comme elle copie déjà les lignes.

### 4.2 Offre d'édition

Même ajout sur `tontine_pack_item` : `slot_label`, `default_article_id` (alias de `article_id`).

Nouvelle table `tontine_pack_item_variant`, figée avec l'offre :

- `id`, `tontine_pack_item_id`, `article_id`, `article_name`, `sort_order`, `tontine_unit_price`

`tontine_unit_price` de la variante doit égaler celui du poste. Le contrôle se fait à la copie depuis le catalogue et à la publication.

### 4.3 Choix du membre

Nouvelle table `tontine_member_pack_choice` :

- `id`, `tontine_member_pack_id`, `tontine_pack_item_id`
- `chosen_article_id`, `chosen_article_name`
- `customized` : vrai si le choix diffère du défaut, ou si l'utilisateur a confirmé la personnalisation
- `chosen_at`, `chosen_by`
- unicité `(tontine_member_pack_id, tontine_pack_item_id)`

À la création du lien pack, le serveur écrit **une ligne par poste**, avec l'article par défaut si aucun choix n'est fourni. Ainsi l'affichage et la commande lisent toujours une valeur, même sans personnalisation.

### 4.4 Demande d'adhésion client

`tontine_membership_request` ne porte aujourd'hui qu'un pack. Ajouter `tontine_membership_request_choice` :

- `request_id`, `tontine_pack_item_id`, `chosen_article_id`

À l'acceptation, ces choix sont recopiés sur le `tontine_member_pack` créé. Choix absent : défaut.

### 4.5 Commande

`tontine_delivery_item` garde `article_id` = article effectivement commandé, et `tontine_pack_item_id` = poste. Ajouter `chosen_from_default` (booléen) pour distinguer un défaut d'une personnalisation, sans changer le calcul du montant : le montant alloué du poste ne change pas.

La substitution de stock continue d'écrire `substituted_from_article_id` par-dessus l'article choisi.

### 4.6 Reprise

Migration des données dans `V177` :

1. Chaque `catalog_pack_item` et `tontine_pack_item` reçoit `slot_label = article_name` et `default_article_id = article_id`.
2. Une variante est créée pour cet article, ordre 0.
3. Pour chaque `tontine_member_pack` actif ou terminé, une ligne de choix est créée avec l'article de la ligne de pack.

## 5. Règles serveur

Service unique `TontinePackChoiceService` (module `tontine`) :

1. Charger les postes de l'offre et leurs variantes.
2. Pour chaque poste, prendre le choix reçu s'il appartient à la liste ; sinon le défaut.
3. Refuser un article hors liste, un poste d'un autre pack, ou un pack non suivi par le membre.
4. Écrire les choix dans la même transaction que le rattachement du pack.
5. Exposer la composition effective : poste, quantité, article retenu, indicateur « personnalisé ».

Branchements :

- `TontinePackEnrollmentService.attachPackOnEnrollment` et `addPack`
- acceptation de `TontineMembershipRequestService`
- `changeMemberPack` : clôturer les choix avec le pack terminé, créer les choix du nouveau pack
- inscription mobile poussée par la synchro v2 (`TONTINE_MEMBER` et `tontinePackUids`)

Prix : `TontinePackOfferService` et `TontinePackCatalogService` calculent la valeur au détail avec l'article par défaut. Une variante à prix différent bloque la publication, avec le nom du poste et des deux articles.

Commande : `TontinePackOrderGenerationService` lit `tontine_member_pack_choice`. Si une ligne de choix manque (membre repris avant backfill incomplet), le défaut du poste est utilisé et l'écart est journalisé.

Besoins : `TontinePackTrackingAndDeliveryService` agrège l'article choisi, plus l'article par défaut seulement pour le stock de secours d'affichage. Le besoin à acheter suit l'article choisi.

## 6. API

### Catalogue — `/api/v2/stock/packs`

`ItemRequest` / `ItemView` gagnent :

- `slotLabel`
- `defaultArticleId`
- `variants[]` : `articleId`, `articleName`, `sortOrder`

### Offre et lecture pack — `/api/v2/tontine/packs`

`PackItemView` gagne `slotLabel`, `customizable` (vrai si plus d'une variante), `variants[]` (sans coût).

`GET /published` et `GET /api/customer/tontine/packs` renvoient les variantes pour que le bouton puisse s'afficher sans second appel. Aucun coût, aucune marge.

### Choix

- Inscription web : le corps d'adhésion accepte `packChoices[]` (`packId`, `packItemId`, `articleId`).
- `POST /api/customer/tontine/join` accepte `packChoices[]`.
- `GET` fiche pack du membre renvoie les choix effectifs.
- `PUT /api/v2/tontine/packs/members/{memberId}/packs/{packId}/choices` : client propriétaire, commercial du membre, gestionnaire. Refus si une commande de pack existe déjà.
- Même écriture côté espace client : `PUT /api/customer/tontine/members/{memberId}/packs/{packId}/choices`.

## 7. Écrans

Libellé du bouton : **Personnaliser**. Il n'apparaît que si le pack a des postes à variantes.

La fenêtre liste chaque poste personnalisable. Chaque poste montre le libellé, l'article retenu, et la liste des articles autorisés. Le défaut est présélectionné. **Enregistrer** ferme la fenêtre. **Annuler** laisse les choix précédents, ou les défauts si rien n'avait été enregistré.

Sous le pack choisi, un résumé affiche chaque poste : `Riz : riz thaïlandais` ou `Riz : rizizia`.

### 7.1 Stock > Packs

Éditeur actuel : article + quantité. Ajouter, pour chaque ligne :

- libellé du poste
- article par défaut
- variantes autorisées, recherche d'articles
- contrôle immédiat : même type d'article n'est pas exigé ici ; le contrôle bloquant est le prix tontine à la publication de l'offre, et un avertissement dès le catalogue si les prix de vente tontine diffèrent

Un pack actif qui change de variantes crée une nouvelle version. Les offres déjà publiées gardent leur version.

### 7.2 Tontine > Packs de l'édition

L'aperçu de l'offre liste le poste, l'article par défaut, les variantes et le prix commun. La composition ne se ressaisit pas.

### 7.3 Inscription

- Web `tontine-enroll` : après sélection d'un pack à variantes, bouton **Personnaliser** et résumé.
- Mobile inscription membre : même bouton, données lues dans SQLite.
- Espace client, inscription téléphone et bureau : après le choix du lot, bouton **Personnaliser**, résumé avant **Confirmer mon inscription**.

### 7.4 Vie de l'adhésion

Afficher le résumé des choix :

- espace client : détail tontine
- web : onglet Packs de la fiche membre
- mobile : fiche membre et **Mes packs**

Tant que la commande n'existe pas, le bouton **Personnaliser** reste disponible pour le client et le commercial. Ensuite le résumé reste, sans bouton.

Commande et livraison : la ligne montre l'article choisi. Si une substitution de stock a eu lieu, l'article livré et l'article choisi restent tous deux lisibles, comme aujourd'hui avec l'article d'origine.

## 8. Mobile hors ligne

SQLite `v73` :

- `tontine_pack_items` : `slotLabel`, `defaultArticleId`
- `tontine_pack_item_variants` : poste, article, nom, ordre, prix
- `tontine_member_pack_choices` : membre, pack, poste, article choisi, nom, `customized`

Synchro v2 :

- le payload `TONTINE_PACK` ajoute postes et variantes dans `items`
- le payload `TONTINE_MEMBER` ajoute les choix dans chaque pack suivi
- l'inscription locale écrit les choix avec le membre, puis la mutation les envoie
- une modification de choix avant commande part dans `sync_outbox`

Le commercial personnalise sans réseau. Le serveur rejoue les mêmes contrôles qu'en ligne. Un choix devenu invalide est refusé à la synchro, avec le message dans la liste des échecs.

## 9. Lots

Ordre obligatoire : le catalogue avant les offres, les offres avant l'adhésion, l'adhésion avant la commande.

### Lot 1 — Catalogue

- `V177` : colonnes, tables, reprise D10
- `CatalogPack`, `CatalogPackItem`, nouvelle entité variante
- `CatalogPackService` : validation des postes, versions, activation
- écran `catalog-packs-page`
- tests : reprise d'un pack à 2 articles ; refus d'un poste sans défaut ; refus du même défaut sur deux postes

### Lot 2 — Offre figée

- copie catalogue → `tontine_pack_item` + variantes, dans `TontinePackOfferService`
- contrôle de prix identique
- aperçu d'offre
- publication refusée si un prix diverge
- tests : offre publiée inchangée après nouvelle version catalogue

### Lot 3 — Adhésion et stockage

- tables de choix membre et demande
- `TontinePackChoiceService`
- défaut écrit même sans personnalisation
- changement de pack, ajout de pack, acceptation de demande
- API de lecture et de modification tant qu'il n'y a pas de commande
- tests de la table §11

### Lot 4 — Commande, besoins, livraison

- génération de commande sur l'article choisi
- besoins sur l'article choisi
- préremplissage de livraison
- substitution : l'article de départ est l'article choisi
- tests : défaut, variante, choix absent, multi-packs

### Lot 5 — Admin web

- bouton et résumé à l'inscription
- onglet Packs : résumé, bouton tant que la commande n'existe pas
- styles existants `--ely-*`, `AlertService` pour les confirmations

### Lot 6 — Espace client

- inscription téléphone et bureau
- détail tontine : résumé pendant toute l'adhésion
- modification tant que la commande n'existe pas
- skill `customer-space-ui-style`

### Lot 7 — Mobile

- migration `v73`, dépôt local, inscription, fiche membre, Mes packs
- hydratation et push synchro v2
- versions `mobile/package.json`, `environment.ts`, `environment.prod.ts`
- skill `mobile-version-bump` : mineur, fonctionnalité visible

### Lot 8 — Documentation

- guides : `user-guide/docs/manager/catalog_packs.md`, `manager/tontine_packs.md`, `commercial/tontine.md`, `commercial/mobile_app.md`, `customer/tontine.md`
- `python user-guide/generate_rag_index.py`
- `python -m mkdocs build -f user-guide/mkdocs.yml -d ../frontend/src/user-guide`
- `schema-catalog.json` pour les nouvelles tables et colonnes queryables
- `docs/CHANGELOG.md` : Backend, Frontend, Mobile, Customer-space en mineur
- `memory-bank/activeContext.md`

## 10. Fichiers principaux

Backend :

- `backend/src/main/resources/db/migration/V177__tontine_pack_item_variants.sql`
- `inventory/domain/CatalogPackItem.java`, `CatalogPackService.java`, `CatalogPackDtos.java`
- `tontine/domain/TontinePackItem.java`, `TontinePackOfferService.java`, `TontinePackCatalogService.java`
- `tontine/application/TontinePackChoiceService.java` (nouveau)
- `tontine/application/TontinePackEnrollmentService.java`, `TontineMembershipRequestService.java`
- `tontine/application/TontinePackOrderGenerationService.java`, `TontinePackTrackingAndDeliveryService.java`
- `tontine/web/TontineV2PackController.java`, `customer/web/CustomerApiController.java`
- `mobilesync/application/MobileSyncHydratorService.java`, `MobileSyncPushService.java`

Écrans :

- `frontend/src/app/features/stock/pages/catalog-packs/catalog-packs-page.component.ts`
- `frontend/src/app/features/tontine/pages/v2/tontine-pack-offer-dialog.component.ts`
- `frontend/src/app/features/tontine/pages/v2/tontine-enroll.component.ts`
- `frontend/src/app/features/tontine/pages/v2/tontine-member-packs-panel.component.ts`
- `customer-space/src/app/features/tontine-join/`
- `customer-space/src/app/features/tontine-detail/`
- `mobile/src/app/features/tontine/pages/member-registration/member-registration.page.ts`
- `mobile/src/app/core/repositories/tontine-pack.repository.ts`
- `mobile/src/app/core/services/migration.service.ts`

## 11. Cas qui faussent l'opération

| Cas | Attendu |
|---|---|
| Pack choisi, bouton jamais ouvert | Chaque poste prend son article par défaut. Les choix sont enregistrés et affichés. |
| Personnalisation partielle | Les postes touchés gardent le choix. Les autres prennent le défaut. |
| Article hors liste du poste | Refus. Rien n'est enregistré. |
| Variante à prix tontine différent du défaut | Publication de l'offre refusée. |
| Offre publiée, catalogue modifié ensuite | L'offre garde ses variantes figées. |
| Demande client avec choix, puis acceptation | Le membre reçoit exactement ces choix. |
| Demande client sans choix | Le membre reçoit les défauts. |
| Deux packs, un seul personnalisé | Chaque pack garde ses propres choix. |
| Changement de pack | Les choix de l'ancien pack ne suivent pas. Le nouveau part sur ses défauts. |
| Modification après création de la commande | Refus. Le résumé reste visible. |
| Commande à la clôture | Les lignes portent les articles choisis, au montant du pack. |
| Besoins magasin | Les quantités suivent les articles choisis. |
| Rupture de l'article choisi | La substitution de stock part de cet article, pas du défaut. |
| Inscription mobile hors ligne | Choix enregistrés en local, puis acceptés ou refusés à la synchro avec le même contrôle. |
| Pack sans variante | Pas de bouton. Comportement identique à aujourd'hui. |
| Client | Aucun coût, aucune marge, aucune part société. |

## 12. Hors périmètre

- Variantes à prix différents, ou supplément payé par le client.
- Personnalisation des packs crédit ou comptant (`pack_offer` reste un brouillon non vendable).
- Remplacement du circuit des substituts de stock.
- Modification des choix après création de la commande, hors substitution magasin.
- Choix de quantité par variante : la quantité reste celle du poste.

## 13. Validation

Le plan attend une validation explicite avant tout code. Les points D1 à D12 sont les hypothèses de travail. Une correction sur D3 (prix), D8 (fenêtre de modification) ou D9 (changement de pack) doit être dite avant le lot 1.
