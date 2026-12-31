# Couverture du mobile commercial

État au 2026-12-31. « Écran » : le geste est fait dans l'application, avec sa base locale. « Serveur seul » : le test appelle l'API, l'application n'est pas exercée. Une ligne « Serveur seul » ou « Aucun » peut cacher un défaut qu'aucun test ne verra.

| Parcours | Couverture automatique | Scénario |
|---|---|---|
| Connexion, première synchronisation | Écran | `00`, `08` |
| Nouveau client hors ligne, deux photos, puis envoi | Écran | `08-commercial-day` |
| Encaissement d'un crédit hors ligne, avec trop-perçu, puis envoi | Écran | `01`, `08-commercial-day` |
| Hub du chef de recouvrement | Écran, partiel | `07` |
| Vente à crédit au nouveau client, en ligne | Écran | `08-commercial-day` |
| Commande en ligne et reçu | Écran | `08-commercial-day` |
| Vente d'une commande (mobile) | Serveur seul | `04` |
| Tontine : inscription et cotisation hors ligne, puis envoi | Écran | `08-commercial-day` |
| Tontine : choix d'articles, livraison | Serveur seul | `01`, `04`, `08-tontine-pack-variants` |
| Modification de fiche, nouvelle photo, renouvellement | **Aucun** | |
| Demande de stock, validée et livrée par le magasin | Écran (ouvert par son adresse : interrupteur fermé en web) | `08-commercial-day` |
| Retour de stock, stock tontine | **Aucun à l'écran** | |
| Rapport journalier | Écran | `08-commercial-day` |
| Versement en caisse (« Ma journée ») | **Aucun à l'écran** | |
| Paie et avances | Serveur seul | `06` |
| Chef de recouvrement : visites, promesses, remises | Serveur seul, partiel | `02`, `05` |

| Vérification technique | Couverture |
|---|---|
| Chaque type reçu du serveur enregistré sur un SQLite réel | `sync-applier.sqlite.spec.ts` |
| Schéma après mise à jour depuis la production (v46) | `sync-applier.sqlite.spec.ts` |
| Saisies non envoyées sur un téléphone en production, puis mise à jour | `upgrade-pending.sqlite.spec.ts` (file d'envoi) ; envoi au serveur vérifié à la main le 2026-12-31 |

## À vérifier sur téléphone

Caméra et détection de visage, lecture du GPS, permissions, impression des reçus, mise à jour de l'APK par-dessus une version contenant des données et des saisies non envoyées.
