# Maquettes — navigation par modules métier

Maquettes de référence du plan [`.cursor/plans/navigation_modules_design_tokens.plan.md`](../../../.cursor/plans/navigation_modules_design_tokens.plan.md).

Version interactive (privée, à partager depuis la page) : <https://claude.ai/artifact/M37jihjbYizXJ32Va2SiGP>

| Fichier | Écran |
|---|---|
| `Main.dc.html` | Accueil : portail des modules et points d'attention, filtrés selon le profil |
| `Domaine-Ventes.dc.html` | Module Ventes & Recouvrement : tableau de bord (vues Gestionnaire, Chef de recouvrement, Magasinier) |
| `Domaine-Stock.dc.html` | Module Stock & Logistique : tableau de bord (vues Magasinier, Responsable magasin, Gestionnaire) |
| `Ventes-Retards.dc.html` | Fonctionnalité d'un module : liste des retards |
| `Correspondance.dc.html` | Correspondance entre le menu actuel et les 8 modules, avec les modules backend associés |
| `canvas.json` | Disposition des écrans sur le canevas |

Les noms de fichiers commencent par « Domaine » pour des raisons historiques ; l'interface, elle, parle de **module** et de **fonctionnalités**.

## Captures

| Accueil | Module Ventes & Recouvrement |
|---|---|
| ![Accueil : portail des modules](captures/01-accueil.png) | ![Module Ventes : tableau de bord](captures/02-module-ventes.png) |

| Module Stock & Logistique | Fonctionnalité Retards |
|---|---|
| ![Module Stock : tableau de bord](captures/03-module-stock.png) | ![Fonctionnalité Retards](captures/04-fonctionnalite-retards.png) |

Règles d'implémentation : skill [`frontend-module-ui-migration`](../../../.cursor/skills/frontend-module-ui-migration/SKILL.md).

## Principes retenus

- Disposition en trois colonnes : liste des modules à gauche, contenu au centre, fonctionnalités du module ouvert à droite.
- Charte : marine `#0a2472` et palette du skill `elykia-pdf-style`, langage visuel des pages rapport v2 (`frontend/src/app/shared/report-ui/styles/_report-v2.scss`) : Inter, chiffres en DM Mono, cartes indicateurs à barre gauche, alertes sur fond pâle.
- Les chiffres sont fictifs. Le bandeau « Simuler le profil » n'existe que dans la maquette.

## Format

Ce sont des fichiers « Design Component » (`.dc.html`) : ils s'affichent dans l'éditeur de canevas, qui fournit `support.js`. Ouverts directement dans un navigateur, ils ne s'affichent pas correctement ; ils servent de référence de structure, de textes et de couleurs pour l'implémentation.
