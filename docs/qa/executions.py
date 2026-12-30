# -*- coding: utf-8 -*-
"""Ce qui a réellement été déroulé sur la pile locale e2e-system (base jetable), et ce que ça a donné."""

# (date, source, scénario, résultat, cause ou anomalie, suite)
EXECUTIONS = [
    ("2026-12-31", "Web automatisé (qa-e2e-system)", "83 scénarios sur 91 (1 ignoré)", "OK", "", ""),
    ("2026-12-31", "Web automatisé", "Sélecteur d'agence après choix d'une agence", "KO puis OK",
     "Défaut : le sélecteur revenait sur son libellé", "PR #467"),
    ("2026-12-31", "Web automatisé", "Cycle d'un contrat dans une nouvelle agence", "KO (test)",
     "Le test n'envoie pas l'agence de travail du contrat", "Scénario à réaligner"),
    ("2026-12-31", "Web automatisé", "Inventaire avec gel : soumission du comptage", "KO (test)",
     "Le test ne décide pas l'écart hors tolérance", "Scénario à réaligner"),
    ("2026-12-31", "Web automatisé", "Packs tontine : création et offre (2 scénarios)", "KO (données)",
     "Prix du pack supérieur à la valeur de l'article choisi (RG-03)", "Scénario à réaligner"),
    ("2026-12-31", "Web automatisé", "Annulation de commande tontine", "KO (test)",
     "Compte COM001 non configuré", "Scénario à réaligner"),
    ("2026-12-31", "Web automatisé", "Préparation de la paie du mois", "KO (test)",
     "Ni agence choisie ni journées arrêtées, toutes deux obligatoires", "Scénario à réaligner"),
    ("2026-12-31", "Espace client automatisé", "9 scénarios (inscription, commande, paiement, tontine, isolation)", "OK",
     "Après correction de la préparation des données (agence de travail)", ""),
    ("2026-12-31", "Espace client automatisé", "Articles de remplacement avec plusieurs agences", "KO puis OK",
     "Défaut : erreur 400 ; la réponse contenait aussi le prix d'achat", "PR #468"),
    ("2026-12-31", "Mobile en navigateur, manuel",
     "Commande acceptée vendue serveur arrêté, puis synchronisée (crédit créé, commande vendue, stock 14 → 12)",
     "OK", "", "PR #466"),
    ("2026-12-31", "API", "Envoi d'une saisie mobile avec identifiant local-…", "KO puis OK",
     "Défaut : refusé par le serveur, ventes, commandes et encaissements bloqués", "PR #466"),
    ("2026-12-31", "Non déroulé", "Parcours pas à pas de la feuille Parcours, hors vente ci-dessus ; appareil réel et impression",
     "À faire", "", ""),
]
