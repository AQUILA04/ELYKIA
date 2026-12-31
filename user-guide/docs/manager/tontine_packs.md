# Packs Tontine prédéfinis (2027)

Les **Packs Tontine** permettent de proposer aux clients, dès l’adhésion à une édition de tontine, des lots d’articles prédéfinis à tarif avantageux en parallèle de la formule libre.

---

## 1. Packs de l'édition (`/tontine/packs`)

Un pack se compose une seule fois, dans **Stock & Logistique → Packs**. Sur une édition de tontine, on l'ajoute comme **offre**, avec ses propres conditions.

<!-- CAPTURE À INSÉRER : écran « Packs de l'édition » avec les colonnes Mise, Inscrits / Quota, Adhésion et Statut. -->

### Ajouter une offre

1. Depuis le module **Tontine**, ouvrez **Packs de l'édition**.
2. Cliquez sur **Ajouter depuis le catalogue**.
3. Choisissez l'édition et un pack **actif** autorisé pour la tontine. Sa composition s'affiche avec les prix tontine du moment ; elle ne se ressaisit pas.
4. Saisissez le prix du pack. La mise journalière est proposée à partir de ce prix (31 jours sur 10 mois, hors part société), arrondie à la centaine supérieure. Vous pouvez la relever par pas de 100, pas la baisser sous la proposition.
5. Indiquez au besoin les agences, les dates d'adhésion (dans celles de l'édition) et le quota.
6. Cliquez sur **Enregistrer le brouillon**, puis sur **Publier**.

Une édition ne propose pas deux fois le même pack. Une offre **publiée** est figée : si le pack du catalogue change ensuite, l'offre garde sa composition.

### Articles au choix

L'offre reprend les postes du catalogue : libellé, article par défaut et variantes. Toutes les variantes d'un poste doivent être au même prix tontine, lu dans la grille de l'agence visée par l'offre ou, à défaut, de votre agence de travail ; sinon l'ajout de l'offre ou sa publication est refusé.

Un membre reçoit l'article par défaut tant qu'il n'a rien choisi. Le bouton **Personnaliser** n'apparaît que pour les packs dont un poste a plusieurs articles : à l'inscription, sur la fiche du membre (packs suivis) et sur une demande d'adhésion. Le résumé affiche par exemple **Riz : riz thaïlandais**. Le choix reste modifiable **tant qu'aucune commande n'existe** ; ensuite il est figé. Le prix du pack et la mise ne changent pas. La commande, les besoins en articles et la livraison suivent l'article choisi.

### Fermer ou archiver

- Lorsqu'un quota est atteint, l'offre se ferme automatiquement aux nouvelles adhésions. Un gestionnaire peut aussi la **Fermer** avec un motif.
- **Archiver** retire une offre sans inscrit. Le même pack peut alors être ajouté de nouveau.
- Hors de ses dates d'adhésion, une offre publiée n'est plus proposée.

### Reprendre les offres d'une édition précédente

1. Cliquez sur **Reprendre une édition**.
2. Choisissez l'édition d'origine puis l'édition ouverte de destination.
3. Cliquez sur **Créer les brouillons**.

Les offres sont reprises en brouillon, aux prix tontine du moment, sans dates d'adhésion. Un prix qui dépasse la nouvelle valeur au détail est ramené à cette valeur. Les offres non reprises sont listées avec leur motif. L'édition d'origine ne change pas. Relisez chaque brouillon avant de le publier.

Les coûts et les marges prévisionnelles restent réservés au gestionnaire.

---

## 2. Suivi de collecte & Prévision des besoins

- **Suivi collecte packs (`/tontine/packs/tracking`)** : affiche l’avancement de chaque membre inscrit sur un pack (disponible, projection de fin d’édition, manque prévu) en plaçant les membres **En retard** en priorité.
- **Besoins en articles (`/tontine/packs/needs`)** : compare le besoin maximal et le besoin probable des packs au stock magasin disponible afin de calculer les quantités à acheter.
- **Bilan packs (`/tontine/packs/dashboard`)** : compare la formule Packs à la formule libre, totalise les remises accordées et la marge prévisionnelle.

---

## 3. Adhésion sur mobile et dans l’Espace Client

- **Application Mobile (hors ligne)** : le catalogue des packs publiés de l’agence est synchronisé localement (`SQLite v48`). Les collectes deux dates (`cotisationDate` / `receivedOn`) et les statuts v2 (`En attente de préparation`, `Prête à remettre`, `Soldée sans livraison`) sont pris en charge.
- **Espace Client** : lors de l’adhésion à une session de tontine, le client peut choisir la **Formule libre** ou sélectionner un **Pack publié** (sans jamais exposer les coûts ni les marges internes).
