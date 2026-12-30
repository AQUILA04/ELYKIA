# -*- coding: utf-8 -*-
"""Parcours de bout en bout : une même donnée suivie d'un canal à l'autre.

Chaque étape : canal | rôle | action | résultat attendu | contrôle après l'étape | écrans traversés.
Écrans : w:<dossier web/features>, m:<page mobile>, c:<route de l'espace client>.
"""

# (code, titre, ce que le parcours prouve, [étapes])
PARCOURS = []


def parcours(code, titre, preuve, etapes):
    PARCOURS.append((code, titre, preuve, [e.split("|") for e in etapes.strip().splitlines()]))


parcours("P01", "Mise en route d'un commercial et de son téléphone",
         "Un commercial créé sur le web peut travailler sur le mobile avec ses seules données.", """
Web|Administrateur|Créer le compte du commercial, son profil et son agence|Compte actif|Droits du profil seuls ; audit renseigné|w:user w:security w:commercial w:staff w:locality w:auth
Web|Gestionnaire|Lui affecter des clients (crédit et tontine)|Portefeuille visible sur sa fiche|Aucun client affecté à deux commerciaux crédit|w:client w:operation
Mobile|Commercial|Se connecter, changer le mot de passe|Accueil affiché|Ancien mot de passe refusé|m:login m:change-password
Mobile|Commercial|Accorder les consentements et lancer le chargement initial|Chargement terminé sans erreur|Clients, articles, prix, packs, crédits en cours et stock identiques au web ; rien d'un autre commercial|m:initial-loading m:dashboard m:tabs m:more
Mobile|Commercial|Parcourir clients, articles, localités et ancien portefeuille|Listes complètes|Nombre de clients égal au portefeuille web|m:clients m:client-detail m:article-list m:locality-list m:former-portfolio
""")

parcours("P02", "Du fournisseur au client : stock demandé sur mobile puis livré sur le terrain",
         "Le commercial obtient du stock et vend avec ce stock sans blocage, en ligne puis hors ligne.", """
Web|Magasinier|Réceptionner une commande fournisseur|Stock magasin augmenté|Noter Q0 = disponible magasin de chaque article|w:stock w:inventory w:article w:article-type
Mobile|Commercial|Créer une demande de stock (réseau obligatoire)|Demande « soumise »|Une seule demande ; magasin inchangé ; notification au gestionnaire|m:stock-operation-create
Web|Gestionnaire|Recevoir la notification et valider|Demande validée|Réservé + quantité ; disponible − quantité ; physique inchangé|w:operation w:notifications
Web|Magasinier|Préparer et remettre|Demande livrée|Magasin physique − ; stock commercial +, au coût FIFO|w:stock
Mobile|Commercial|Synchroniser|Stock reçu visible|Quantités identiques au web ; demande au statut livré|m:sync-manual m:stock-operation-detail
Mobile|Commercial|Couper le réseau et livrer à crédit un client avec ce stock|Vente enregistrée, reçu imprimé|Stock mobile − quantités ; vente marquée non synchronisée|m:distributions-list m:new-distribution
Mobile|Commercial|Tenter de vendre plus que le stock restant|Refus|Stock jamais négatif|m:new-distribution m:edit-distribution
Mobile|Commercial|Rétablir le réseau et synchroniser|Vente envoyée|Une seule vente côté serveur|m:sync-automatic
Web|Gestionnaire|Ouvrir la vente du client et le stock du commercial|Vente présente avec ses articles|Stock commercial = Q reçu − Q vendu ; créance = total − avance ; vue 360 à jour|w:sale w:credit w:client
Mobile|Commercial|Retourner au magasin le stock invendu|Retour soumis|Aucun stock déplacé à ce stade|m:stock-operation-create
Web|Magasinier|Inspecter et valider le retour|Retour validé|Magasin + unités bonnes ; stock commercial à zéro ; Q0 = magasin + vendu + abîmé|w:stock
""")

parcours("P03", "Commande prise hors ligne par le commercial, menée à terme sur le web",
         "Une commande saisie sans réseau arrive sur le serveur et poursuit son cycle jusqu'au recouvrement.", """
Mobile|Commercial|Sans réseau, enregistrer la commande d'un client|Commande « en attente » locale|Aucun stock réservé côté serveur|m:new-order m:order-list
Mobile|Commercial|Modifier la commande avant synchronisation|Commande corrigée|Total recalculé|m:edit-order m:order-detail
Mobile|Commercial|Rétablir le réseau et synchroniser|Commande envoyée, sans erreur de synchro|Une seule commande serveur, mêmes articles et montant|m:sync-manual m:sync-error-list
Web|Gestionnaire|Ouvrir la liste des commandes|Commande du personnel visible, au bon commercial|Notification reçue|w:orders
Web|Gestionnaire|Accepter la commande|Statut acceptée|Réservation magasin + ; disponible −|w:orders w:stock
Mobile|Commercial|Synchroniser|Statut « acceptée » visible|Même montant des deux côtés|m:order-list
Mobile|Commercial|Sans réseau, toucher « Vendre » sur la commande acceptée, puis rétablir le réseau et synchroniser|Commande « vendue » et vente créée|Réservation relâchée ; stock du commercial débité une seule fois ; une seule vente, au même montant|m:order-detail m:sync-manual
Web|Gestionnaire|Accepter une autre commande et la vendre depuis le web|Commande « vendue » et vente créée|Réservation relâchée ; stock sorti une seule fois ; une seule vente|w:orders w:sale
Mobile|Commercial|Synchroniser puis encaisser la première mise|Vente visible et encaissement accepté|Reste = total − mise ; web à jour après synchro|m:recovery m:client-detail
Web|Gestionnaire|Refuser une seconde commande saisie sur mobile|Statut refusée|Visible sur le mobile après synchro ; aucune réservation|w:orders
""")

parcours("P04", "Vente de bout en bout : crédit, recouvrement, remise d'espèces",
         "L'argent encaissé sur le terrain arrive dans la trésorerie sans écart.", """
Web|Gestionnaire|Ouvrir la journée comptable|Journée inscriptible|Une seule journée par agence|w:accounting-day
Mobile|Commercial|Consulter la liste de recouvrement du jour|Clients à visiter|Liste égale aux échéances du jour|m:recovery-client-list
Mobile|Commercial|Encaisser en ligne puis hors ligne, imprimer les reçus|Encaissements enregistrés|Reste à payer exact après chacun|m:recovery
Mobile|Commercial|Saisir un reliquat (trop-perçu)|Reliquat crédité au client|Montant non compté dans la créance|m:recovery m:client-detail
Mobile|Commercial|Synchroniser, ouvrir Ma caisse et le rapport du jour|Totaux affichés|Caisse = somme des reçus ; rapport égal|m:my-cash m:rapport-journalier
Web|Caissier|Recevoir la remise et compter les espèces|Remise validée|Coffre + compté ; solde du commercial à zéro|w:cash-desk w:recovery
Web|Gestionnaire|Déposer en banque et enregistrer une dépense|Mouvements tracés|Coffre − ; banque + ; état du jour exact|w:finance w:deposit w:expense w:out
Web|Gestionnaire|Fermer la journée|Journée close|Total = encaissements + comptant + tontine − dépenses|w:accounting-day w:dashboard
Mobile|Commercial|Synchroniser le lendemain|Caisse remise à zéro|Aucune saisie rejouée|m:my-cash
""")

parcours("P05", "Nouveau client créé sur le terrain",
         "Une fiche saisie hors ligne devient un client complet, utilisable partout.", """
Mobile|Commercial|Sans réseau, créer localité puis client avec photos et position|Fiche locale|Doublon de téléphone signalé|m:new-locality m:new-client
Mobile|Commercial|Vendre ou inscrire aussitôt ce client|Saisie acceptée|Liée à la fiche locale|m:new-distribution
Mobile|Commercial|Synchroniser|Client puis opération envoyés dans l'ordre|Une seule fiche, photos reçues|m:sync-manual
Web|Secrétaire|Vérifier le dossier dans la file|Vérifié ou rejeté|Rejet : commande et vente refusées|w:client
Mobile|Commercial|Synchroniser et modifier la fiche|Statut à jour, modification envoyée|Web affiche la nouvelle valeur|m:edit-client
""")

parcours("P06", "Inscription depuis l'espace client, validée ou rejetée sur le web",
         "Un inconnu devient client, puis continue en self-service.", """
Espace client|Visiteur|Consulter la vitrine et la politique de confidentialité|Pages accessibles sans compte|Aucun prix d'achat ni donnée interne|c:home c:confidentialite c:suppression-compte
Espace client|Visiteur|S'inscrire : téléphone, code, code secret|Compte « en attente »|Règles d'âge et de préfixe appliquées|c:auth
Espace client|Client|Déposer la pièce d'identité et le dépôt initial|Dossier transmis|Fonctions réservées bloquées tant que non validé|c:onboarding
Web|Gestionnaire|Ouvrir les inscriptions, voir la pièce et la preuve|Dossier complet|Notification reçue|w:client-registrations
Web|Gestionnaire|Rejeter un premier dossier avec motif|Rejeté|Client informé ; aucune commande possible ; aucun solde crédité|w:client-registrations
Web|Gestionnaire|Activer un second dossier avec commerciaux crédit et tontine et valider le dépôt|Client actif|Solde du compte = dépôt validé, une seule fois|w:client-registrations w:client
Espace client|Client|Se connecter et ouvrir tableau de bord, profil et notifications|Compte actif|Solde et profil exacts|c:dashboard c:profile c:notifications c:support
Mobile|Commercial affecté|Synchroniser|Nouveau client visible|Coordonnées et photos identiques|m:clients
""")

parcours("P07", "Commande depuis l'espace client jusqu'au paiement",
         "La commande en ligne est traitée par l'agence, visible du commercial et payée par le client.", """
Espace client|Client|Parcourir le catalogue, remplir le panier avec un substitut, commander|Confirmation avec référence|Aucun stock réservé avant acceptation|c:catalog c:cart c:order-confirmation
Web|Gestionnaire|Ouvrir les commandes en ligne et accepter|Acceptée|Réservation magasin ; client notifié|w:orders
Mobile|Commercial|Synchroniser|Commande du client visible|Mêmes articles et montant|m:order-list m:order-detail
Espace client|Client|Suivre la commande|Statut à jour|Identique au web|c:orders/:id
Web|Gestionnaire|Vendre la commande|Vente créée|Réservation relâchée, stock sorti une fois|w:orders w:sale
Espace client|Client|Ouvrir ses achats et l'échéancier|Achat visible|Reste à payer identique au web|c:purchases c:purchases/:id c:purchases/:id/timeline
Espace client|Client|Déclarer un paiement mobile money avec preuve|Déclaration « en attente »|Créance inchangée|c:payment/:id
Web|Gestionnaire|Valider la déclaration ; en rejeter une seconde|Validée et rejetée|Validée : créance − une fois, trésorerie + ; rejetée : aucun effet ; client notifié|w:customer-payments
Espace client|Client|Payer en ligne (automatique) et rejouer le retour|Paiement confirmé|Pris une seule fois|c:payment/:id
Mobile|Commercial|Synchroniser|Reste à payer à jour|Pas de double encaissement de la même échéance|m:recovery
""")

parcours("P08", "Commande client refusée",
         "Un refus ne laisse aucune trace dans le stock ni les comptes.", """
Espace client|Client|Passer une commande|En attente|Noter disponible magasin|c:cart
Web|Gestionnaire|Refuser|Refusée|Disponible inchangé|w:orders
Espace client|Client|Consulter puis recommander|Refus visible ; nouvelle commande possible|Aucune vente ni créance|c:orders/:id c:catalog
Mobile|Commercial|Synchroniser|Statut refusée|Pas d'action possible dessus|m:order-list
""")

parcours("P09", "Adhésions et frais déclarés par le client",
         "La déclaration d'adhésion est validée ou rejetée sur le web et le client en voit l'effet.", """
Espace client|Client|Ouvrir Adhésions et déclarer un paiement d'adhésion|Déclaration en attente|Aucun droit ouvert|c:adhesions
Web|Gestionnaire|Rejeter avec motif depuis la fiche client|Rejetée|Aucun encaissement|w:client
Espace client|Client|Redéclarer|Nouvelle déclaration|Motif précédent visible|c:adhesions c:notifications
Web|Gestionnaire|Valider|Adhésion à jour|Encaissement une seule fois en trésorerie|w:client w:finance
Espace client|Client|Commander un article soumis à adhésion|Commande acceptée par le système|Contrôle d'adhésion passé|c:adhesions c:cart
""")

parcours("P10", "Tontine demandée depuis l'espace client",
         "Demande d'adhésion, décision sur le web, cotisation sur le terrain, suivi par le client.", """
Espace client|Client|Choisir session, pack et mise, déclarer le droit d'entrée|Demande en attente|Pas encore membre ; premier versement impossible avant acceptation|c:tontines c:tontines/join
Web|Gestionnaire|Rejeter une première demande avec motif|Rejetée|Aucun membre ; droit non encaissé ; client informé|w:tontine
Web|Gestionnaire|Approuver une seconde en choisissant le commercial|Membre créé|Droit encaissé une fois ; mise du pack|w:tontine
Espace client|Client|Ouvrir sa tontine|Adhésion visible avec pack|Mêmes montants que le web|c:tontines/:id
Mobile|Commercial|Synchroniser puis collecter deux mises|Membre présent, collectes enregistrées|Cotisé + ; caisse +|m:tontine-dashboard m:member-detail m:collection-recording
Espace client|Client|Consulter l'historique et cotiser par mobile money|Collectes visibles ; déclaration en attente|Solde net, sans part société|c:tontines/:id/timeline c:tontines/:id/payment
Web|Gestionnaire|Valider la cotisation déclarée|Collecte créée|Comptée une seule fois, visible sur web, mobile et espace client|w:customer-payments w:tontine
""")

parcours("P11", "Tontine terrain : adhésion, commande, sortie de stock, remise",
         "Le commercial mène un membre de l'inscription à la remise du pack avec son propre stock tontine.", """
Web|Gestionnaire|Créer la session, les packs et les publier|Offre disponible|Visible sur mobile et espace client|w:tontine w:tontine-allocation-admin
Mobile|Commercial|Hors ligne, inscrire un client à un pack et collecter|Membre et collecte locaux|Droit d'entrée et collecte dans Ma caisse|m:member-registration m:collection-recording m:my-packs
Mobile|Commercial|Synchroniser|Membre puis collectes envoyés|Aucun doublon|m:sync-manual
Mobile|Commercial|Composer la commande du membre et fixer la date|Commande dans la limite du disponible|Aucun stock sorti|m:order-edit
Mobile|Commercial|Demander le stock tontine correspondant (réseau obligatoire)|Demande soumise|Une seule demande|m:stock-operation-create
Web|Gestionnaire et magasinier|Valider et remettre|Stock tontine du commercial crédité|Magasin − ; stock crédit inchangé|w:stock-tontine w:stock
Mobile|Commercial|Synchroniser et enregistrer la remise|Remise saisie, reçu|Stock tontine −|m:delivery-creation
Web|Gestionnaire|Suivre la remise jusqu'à « livrée »|Statut final|Disponible consommé ; reliquat ou espèces selon la mise ; une seule fois|w:tontine
Espace client|Client|Consulter sa tontine|Livraison visible|Solde restant identique au web|c:tontines/:id
Mobile|Commercial|Demander l'annulation d'une collecte erronée|Demande envoyée|Rien annulé avant décision|m:member-detail
Web|Gestionnaire|Approuver l'annulation|Collecte annulée|Cotisé, caisse et espace client corrigés après synchro|w:tontine
Mobile|Commercial|Retourner le stock tontine restant|Retour soumis puis validé sur le web|Magasin + ; stock tontine à zéro|m:stock-operation-create
""")

parcours("P12", "Chef de recouvrement : du retard à la régularisation",
         "Les contrôles terrain du chef reviennent sur le web et chez le commercial.", """
Web|Gestionnaire|Constater les retards et affecter la tournée|Tournée préparée|Retards égaux à l'échéancier|w:recovery
Mobile|Chef de recouvrement|Ouvrir son espace, planifier et emporter le paquet hors ligne|Plan disponible sans réseau|Seuls les clients du plan et de son agence|m:rm-dashboard m:rm-plan m:rm-hub m:rm-tabs
Mobile|Chef de recouvrement|Visiter : contact, promesse, contrôle de carnet, inscription tontine|Saisies locales|Écarts calculés|m:rm-clients m:rm-field m:rm-more
Mobile|Chef de recouvrement|Synchroniser et clôturer la tournée|Envoyé sans doublon|Plan clos|m:sync-manual
Web|Gestionnaire|Traiter les écarts et la prise en charge|Écarts décidés|Dette ou correction tracée ; PDF de tournée|w:carnet-ecart w:debt
Mobile|Commercial|Synchroniser, prendre en charge l'inscription du chef|Membre visible|Relance levée|m:enrolments
""")

parcours("P13", "Erreur de synchronisation et correction",
         "Une saisie refusée n'est ni perdue ni doublée.", """
Mobile|Commercial|Sans réseau, vendre à un client|Vente locale|Stock mobile diminué|m:new-distribution
Web|Gestionnaire|Entre-temps, donner à ce client un autre crédit en cours|Crédit actif|Unicité en vigueur|w:credit
Mobile|Commercial|Synchroniser|Refus visible avec le motif|Aucune vente serveur|m:sync-error-list m:sync-error-detail
Mobile|Commercial|Corriger ou abandonner la saisie|File vide|Stock mobile de nouveau égal au web|m:sync-error-detail m:distributions-list
Web|Gestionnaire|Consulter les anomalies et l'historique|Incident tracé|Auteur et heure exacts|w:history
""")

parcours("P14", "Paie du mois, du terrain au bulletin",
         "Les encaissements et avances du mois se retrouvent sur la rémunération du commercial.", """
Mobile|Commercial|Consulter profil et rémunération, demander une avance|Demande envoyée|Une seule avance|m:my-profile m:my-remuneration
Web|Gestionnaire|Approuver l'avance|Avance payée|Trésorerie − une fois|w:staff w:finance
Web|Gestionnaire|Préparer et clôturer la paie|Bulletin calculé|Commission = encaissements du mois ; avance retenue|w:staff w:gestion
Mobile|Commercial|Synchroniser et ouvrir son bulletin|Montants visibles|Identiques au web|m:my-remuneration
""")

parcours("P15", "Fin de mois et pilotage",
         "Les rapports reflètent tout ce qui a été saisi sur les trois canaux.", """
Web|Gestionnaire|Ouvrir tableaux de bord et rapports|Chiffres du mois|Ventes, encaissements et commandes incluent mobile et espace client, sans doublon|w:dashboard w:dashboard-chart w:module-home w:report w:bi
Web|Gestionnaire|Faire l'inventaire et l'arrêté de stock|Valorisation|Magasin + commerciaux = stock théorique|w:inventory
Web|Administrateur|Contrôler l'activité de l'espace client et interroger l'assistant|Sessions et réponses visibles|Aucune donnée sensible exposée|w:customer-activity-audit w:ai-chat
Web|Administrateur|Vérifier paramètres, charte, numéros mobile money, licence et recrutement|Réglages appliqués|Reçus et espace client à la charte|w:parameters w:company-settings w:mobile-money-config w:license w:recruitment w:account
""")
