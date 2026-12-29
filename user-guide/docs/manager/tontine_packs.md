# Packs Tontine prédéfinis (2027)

Les **Packs Tontine** permettent de proposer aux clients, dès l’adhésion à une édition de tontine, des lots d’articles prédéfinis à tarif avantageux en parallèle de la formule libre.

---

## 1. Catalogue des packs (`/tontine/packs`)

1. Depuis le module **Tontine**, ouvrez **Packs prédéfinis → Catalogue des packs**.
2. Chaque pack regroupe au moins **2 articles distincts** valorisés sur la grille tarifaire tontine, avec un prix pack inférieur ou égal à la valeur au détail et une mise journalière associée (plancher 200 FCFA/j).
3. Une fois **publié**, un pack est figé pour l’édition en cours afin de garantir les conditions aux membres déjà inscrits. Pour créer une variante ou préparer l’édition suivante, utilisez **Dupliquer**.
4. Lorsqu’un quota est atteint, le pack se ferme automatiquement aux nouvelles adhésions. Un gestionnaire peut également le **Fermer** manuellement avec un motif.
5. Les coûts et marges prévisionnelles restent réservés au gestionnaire.
6. Les packs réutilisables se préparent dans **Stock & Logistique → Packs**. Les offres déjà présentes dans une édition ont été reprises et restent liées à ces packs.

---

## 2. Suivi de collecte & Prévision des besoins

- **Suivi collecte packs (`/tontine/packs/tracking`)** : affiche l’avancement de chaque membre inscrit sur un pack (disponible, projection de fin d’édition, manque prévu) en plaçant les membres **En retard** en priorité.
- **Besoins en articles (`/tontine/packs/needs`)** : compare le besoin maximal et le besoin probable des packs au stock magasin disponible afin de calculer les quantités à acheter.
- **Bilan packs (`/tontine/packs/dashboard`)** : compare la formule Packs à la formule libre, totalise les remises accordées et la marge prévisionnelle.

---

## 3. Adhésion sur mobile et dans l’Espace Client

- **Application Mobile (hors ligne)** : le catalogue des packs publiés de l’agence est synchronisé localement (`SQLite v48`). Les collectes deux dates (`cotisationDate` / `receivedOn`) et les statuts v2 (`En attente de préparation`, `Prête à remettre`, `Soldée sans livraison`) sont pris en charge.
- **Espace Client** : lors de l’adhésion à une session de tontine, le client peut choisir la **Formule libre** ou sélectionner un **Pack publié** (sans jamais exposer les coûts ni les marges internes).
