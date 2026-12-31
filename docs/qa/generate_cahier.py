# -*- coding: utf-8 -*-
"""Génère docs/qa/cahier-tests-systeme.xlsx.

Cas décrits dans l'ordre des dépendances (journée type puis mois). Le script échoue si un scénario
des suites e2e système n'est repris par aucun cas.

Usage : python docs/qa/generate_cahier.py [chemin du cahier par lot à reprendre en annexe]
"""
import re
import sys
from collections import Counter
from pathlib import Path

import openpyxl
from openpyxl.styles import Alignment, Border, Font, PatternFill, Side
from openpyxl.worksheet.datavalidation import DataValidation

sys.path.insert(0, str(Path(__file__).parent))
from parcours import PARCOURS  # noqa: E402
from executions import EXECUTIONS  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(__file__).with_name("cahier-tests-systeme.xlsx")

W = "frontend/e2e/system/"
M = "mobile/e2e/system/"
C = "customer-space/e2e/system/"
SUITES = {
    "W0H": W + "layer-0-foundation/00-e2e-control-health", "W0A": W + "layer-0-foundation/01-auth-rbac",
    "W0B": W + "layer-0-foundation/02-company-branding", "W0O": W + "layer-0-foundation/03-organization-staff",
    "W0C": W + "layer-0-foundation/04-client-lifecycle-2027", "W0P": W + "layer-0-foundation/05-parameters-recruitment",
    "W0S": W + "layer-0-foundation/06-secretary-verification-2027",
    "W1R": W + "layer-1-stock/01-catalog-supply-reception", "W1F": W + "layer-1-stock/02-commercial-stock-flow",
    "W1T": W + "layer-1-stock/03-transfers-inventory-close", "W1S": W + "layer-1-stock/04-article-substitutes",
    "W2C": W + "layer-2-operations/01-sale-credit-recovery", "W2P": W + "layer-2-operations/02-sale-cash-register",
    "W2T": W + "layer-2-operations/03-tontine-sessions-packs", "W2F": W + "layer-2-operations/04-finance-cashdesk-fiscal",
    "W2O": W + "layer-2-operations/05-tontine-overdue-credit", "W2B": W + "layer-2-operations/06-tontine-order-cancel-board",
    "W3C": W + "layer-3-downstream/01-carnet-rm", "W3P": W + "layer-3-downstream/02-payroll",
    "W3R": W + "layer-3-downstream/03-recovery-hub-complete",
    "W4R": W + "layer-4-analytics/01-reporting-pdf-excel", "W4B": W + "layer-4-analytics/02-bi-insights",
    "W4I": W + "layer-4-analytics/03-elykia-ia", "W4G": W + "layer-4-analytics/04-golden-chain-full-ui",
    "MB": M + "00-system-boot", "M1": M + "01-commercial-offline-sync", "M2": M + "02-rm-offline-controls",
    "M3": M + "03-substitutes-verification-overdue", "M4": M + "04-sync-engine-v2-delta-cascade",
    "M5": M + "05-rm-sync-v2-unified-outbox", "M6": M + "06-payroll-self-service", "M7": M + "07-rm-complete-hub",
    "CB": C + "00-system-boot", "C1": C + "01-onboarding-orders-pay", "C2": C + "02-tontine-packs-client",
    "C3": C + "03-cart-substitutes", "C4": C + "04-registration-validation-rules",
    "C5": C + "desktop/01-onboarding-desktop",
    "W2V": W + "layer-2-operations/04-tontine-pack-variants",
    "MV": M + "08-tontine-pack-variants-sync", "CV": C + "05-tontine-pack-variants-client",
}


def e2e_tests():
    found = {}
    for alias, rel in SUITES.items():
        text = (ROOT / (rel + ".spec.ts")).read_text(encoding="utf-8")
        titles = re.findall(r"^\s*test\(\s*(['\"`])(.+?)\1", text, re.M)
        for index, (_, title) in enumerate(titles, 1):
            found[f"{alias}#{index}"] = (rel + ".spec.ts", title)
    return found


# Contrôles en cascade réutilisés.
STOCK_NONE = "Magasin (physique, réservé, disponible, lots) et stock commercial inchangés ; aucun mouvement ajouté."
NOTHING = "Aucune écriture : ni stock, ni créance, ni caisse, ni compte client, ni journal de mouvements."
AUDIT = "Auteur, date et agence enregistrés ; notification à la bonne personne."

# (période, moment, module, préfixe, [cas])
# cas : (type, priorité, canal, rôle, titre, préconditions, étapes, attendu, cascade, sources)
N, A, L, D = "Nominal", "Alternatif", "Limite", "Droits"
PHASES = []


def phase(period, moment, module, prefix, cases):
    PHASES.append((period, moment, module, prefix, cases))


phase("J0 Mise en service", "Avant ouverture", "Socle et connexion", "SOC", [
    (N, "P1", "API", "Testeur", "Environnement prêt : santé, horloge, bouchons OTP et paiement", "Application déployée", "Vérifier la santé du serveur, l'horloge de test, les bouchons OTP et PayGate", "Tous répondent ; l'horloge avance et revient", "Relevé initial de stock cohérent entre deux lectures", "W0H#1 W0H#2 W0H#3 MB#1 CB#1"),
    (N, "P1", "Web", "Administrateur", "Connexion, profil, menu et déconnexion", "SOC-001", "Se connecter, ouvrir le menu des modules, se déconnecter", "Accueil affiché, puis retour à la connexion", "Jeton supprimé ; page protégée refusée après déconnexion", "W0A#1 W0A#2 W0H#4"),
    (A, "P1", "Web, Mobile", "Tous", "Chaque profil opérationnel atteint son accueil", "SOC-002", "Se connecter avec gestionnaire, magasinier, commercial, secrétaire, chef de recouvrement, caissier", "Chaque profil voit seulement ses menus", "Aucune entrée de menu menant à un refus 403", "W0A#3 M7#1"),
    (L, "P1", "Web", "Tous", "Mot de passe faux et accès sans session", "SOC-002", "Saisir un mauvais mot de passe ; ouvrir une adresse protégée sans session", "Message d'erreur, redirection vers la connexion", "Aucun jeton stocké", "W0A#4 W0A#5"),
    (D, "P1", "Web", "Commercial", "Un commercial n'accède ni à la charte ni à son API", "SOC-002", "Ouvrir l'écran de la charte, puis appeler l'API en écriture", "Accès refusé", "Charte inchangée", "W0A#6 W0B#4"),
    (L, "P1", "Web", "Administrateur", "Désactiver un utilisateur coupe ses accès", "Utilisateur de test connecté", "Désactiver le compte puis rafraîchir sa session", "Connexion et rafraîchissement refusés", "Sa file mobile non synchronisée reste lisible mais n'écrit rien", "W0A#7"),
    (N, "P2", "Web", "Administrateur", "Charte de la société : couleurs, logo, retour par défaut", "SOC-002", "Changer les couleurs, charger un PNG, recharger, puis réinitialiser", "Charte conservée après rechargement, puis défaut", "Version du thème incrémentée ; documents PDF suivants à la nouvelle charte", "W0B#1 W0B#2"),
    (L, "P2", "Web", "Administrateur", "Couleurs illisibles et logo SVG piégé refusés", "SOC-002", "Saisir un contraste inférieur à 4,5:1 puis charger un SVG avec script", "Refus avec motif", "Charte précédente intacte", "W0B#3"),
])
phase("J0 Mise en service", "Avant ouverture", "Paramètres, agences et personnel", "ORG", [
    (N, "P1", "Web", "Gestionnaire", "Créer une localité, un agent et son contrat", "SOC-002", "Créer la localité puis l'agent avec contrat", "Localité, agent et contrat visibles", "Localité proposée à la création client ; " + AUDIT, "W0O#4"),
    (A, "P1", "Web", "Administrateur", "Créer une seconde agence, suspendre et réactiver un agent", "ORG-001", "Créer l'agence, valider le contrat, suspendre, réactiver, avancer l'horloge", "Statuts et alertes suivent", "Agent suspendu : aucune saisie possible ; historique conservé", "W0O#5"),
    (N, "P1", "Web", "Gestionnaire multi-agence", "Le sélecteur d'agence change les listes", "ORG-002", "Changer d'agence dans l'en-tête, ouvrir stock et tontine", "Listes propres à l'agence choisie", "Aucune donnée d'une autre agence ; une saisie part dans l'agence affichée", "W0O#1 W0O#2"),
    (L, "P1", "Web", "Gestionnaire", "Contrats aux dates qui se chevauchent", "ORG-001", "Créer un second contrat sur la même période ; refaire avec un commercial", "Refus, et 403 pour le commercial", "Contrats inchangés", "W0O#6"),
    (A, "P3", "Web", "Administrateur", "Délier un compte OAuth2", "Compte lié", "Cliquer Délier sur la fiche utilisateur", "Lien supprimé", "Connexion par mot de passe toujours possible", "W0O#3"),
    (N, "P2", "Web", "Administrateur", "Changer un paramètre puis le rétablir", "SOC-002", "Basculer la validation automatique des commandes tontine, lire sans session, rétablir", "Valeur prise en compte puis rétablie", "Le parcours concerné suit la valeur sans redémarrage", "W0P#1 W0P#3"),
    (D, "P2", "Web", "Commercial", "Un commercial ne modifie aucun paramètre", "SOC-002", "Appeler la modification d'un paramètre", "403", "Valeur inchangée", "W0P#4"),
    (N, "P3", "Web", "Gestionnaire", "Offre d'emploi : créer, publier, retirer", "SOC-002", "Créer, publier puis retirer une offre ; en tenter une sans titre", "Cycle complet ; offre sans titre refusée", "Offre retirée absente de la liste publique", "W0P#2 W0P#5"),
    (L, "P1", "Web", "Administrateur", "Paramètres sensibles avant la campagne", "SOC-002", "Relever mise minimale pack, seuil d'espèces, distribution sur commande seule, fin de session", "Valeurs conformes à celles de la production", "Les consigner dans la feuille Jeu de données", ""),
])
phase("J1 Journée type", "07h30 Préparation", "Clients", "CLI", [
    (N, "P1", "Web", "Gestionnaire", "Créer un client complet et consulter sa vue 360", "ORG-001", "Créer le client avec pièce, photos, GPS, quartier, commercial crédit et tontine", "Client actif dans la liste", "Compte de collecte, vue 360 et règles de validation cohérents ; client visible sur le mobile du commercial", "W0C#1"),
    (L, "P1", "Web", "Gestionnaire", "Téléphone hors Togo, mineur, quartier inconnu", "CLI-001", "Saisir successivement chaque valeur invalide", "Refus avec le motif exact", "Aucun client créé", "W0C#3"),
    (L, "P1", "Web, Mobile", "Gestionnaire, Commercial", "Doublon de téléphone ou de pièce", "CLI-001", "Recréer un client avec le même numéro puis la même pièce, en ligne et hors ligne", "Refus, ou anomalie signalée à la synchronisation", "Une seule fiche ; aucune vente rattachée à un doublon", ""),
    (A, "P1", "Web", "Secrétaire", "File « Clients à vérifier » limitée à l'agence", "CLI-001", "Ouvrir la file, vérifier puis rejeter un dossier", "Statuts mis à jour avec historique", "Client rejeté : toute nouvelle commande refusée (web, mobile, espace client)", "W0S#1"),
    (D, "P1", "Web, Mobile", "Commercial", "Un commercial ne vérifie pas un client", "CLI-004", "Ouvrir la file et tenter une vérification", "Refus", "File inchangée", "W0S#2 M3#5"),
    (A, "P2", "Web", "Secrétaire", "Rouvrir un dossier rejeté", "CLI-004", "Rouvrir sans motif, puis avec motif et acceptation", "Sans motif : refus ; avec motif : client de nouveau commandable", "Ligne d'historique ajoutée", ""),
    (D, "P1", "Web", "Commercial", "Archivage réservé aux ayants droit", "CLI-001", "Tenter d'archiver avec un commercial", "403", "Client inchangé", "W0C#4"),
])
phase("J1 Journée type", "07h45 Approvisionnement", "Catalogue, fournisseurs, réceptions", "ACH", [
    (N, "P1", "Web", "Magasinier, Gestionnaire", "Fournisseur, commande d'achat, réception complète", "ORG-001, articles au catalogue", "Créer le fournisseur, la commande, la réception ; soumettre et valider ; imprimer", "Réception validée, PDF lisible", "Magasin physique et disponible + quantité reçue ; un lot FIFO au coût d'achat ; un mouvement ; commande soldée", "W1R#1"),
    (A, "P1", "Web", "Magasinier", "Réception partielle avec unités rejetées", "Commande d'achat ouverte", "Saisir reçu, accepté et rejeté", "Réception partielle validée", "Seules les unités acceptées entrent en stock ; reste à recevoir exact", "W1R#2"),
    (A, "P1", "Web", "Gestionnaire", "Refuser une réception soumise", "Réception soumise", "Refuser avec motif", "Statut refusé", STOCK_NONE, "W1R#3"),
    (L, "P1", "Web", "Gestionnaire, Commercial", "Commande à quantité nulle ou sans ligne ; écriture par un commercial", "ORG-001", "Tenter les trois saisies", "Refus", STOCK_NONE, "W1R#4"),
    (L, "P1", "Web", "Magasinier", "Valider deux fois la même réception", "ACH-001", "Double clic, puis valider depuis deux postes", "Une seule validation", "Un seul lot et un seul mouvement", ""),
    (L, "P2", "Web", "Magasinier", "Recevoir plus que commandé", "Commande d'achat ouverte", "Saisir une quantité supérieure au reste", "Refus ou écart explicite", "Stock conforme à ce qui est accepté", ""),
    (N, "P2", "Web", "Gestionnaire", "Déclarer un substitut de même type", "Deux articles du même type", "Ajouter le substitut sur la fiche article", "Substitut affiché", "Proposé sur mobile et espace client quand l'article manque", "W1S#1 M3#2"),
    (D, "P2", "Web", "Commercial", "Un commercial ne modifie pas les substituts", "ACH-007", "Tenter le remplacement", "403", "Substituts et stock inchangés", "W1S#2"),
])
phase("J1 Journée type", "08h00 Dotation", "Stock commercial", "STK", [
    (N, "P1", "Web, Mobile", "Commercial, Gestionnaire, Magasinier", "Demande, validation, préparation, remise au commercial", "ACH-001", "Demander, valider, imprimer le bon de prélèvement, préparer, remettre", "Demande livrée", "Validation : réservé +, disponible −, physique inchangé. Remise : physique et réservé −, stock commercial + au coût FIFO, mouvements des deux côtés", "W1F#1"),
    (A, "P1", "Web", "Magasinier", "Préparation partielle avec reliquat à livrer", "Demande validée", "Préparer moins que demandé et choisir le reliquat", "Partie remise, reliquat suivi", "Réservé égal au reliquat ; commercial + quantité préparée seulement", "W1F#2"),
    (A, "P1", "Web", "Gestionnaire", "Transfert interne crédit vers tontine", "STK-001", "Transférer 3 unités", "Transfert enregistré", "Crédit −3, tontine +3 ; magasin sans aucun mouvement", "W1F#3 W1F#6"),
    (A, "P1", "Web, Mobile", "Commercial, Magasinier", "Retour commercial avec unités abîmées", "STK-001", "Créer le retour, inspecter, valider", "Retour validé", "Après inspection : " + STOCK_NONE + " Après validation : commercial − total retourné, magasin + unités bonnes seulement", "W1F#4"),
    (L, "P1", "Web", "Gestionnaire", "Demande supérieure au disponible, puis annulation", "ACH-001", "Valider une demande trop grande, puis annuler", "Validation partielle ou refus ; annulation possible", "Réservation entièrement relâchée ; disponible revenu à la valeur initiale", "W1F#5"),
    (D, "P1", "Web", "Commercial", "Un commercial ne valide pas sa demande", "Demande soumise", "Tenter la validation", "403", STOCK_NONE, "W1F#5"),
    (L, "P1", "Mobile", "Commercial", "Même demande envoyée deux fois (réseau coupé)", "Mobile synchronisé", "Envoyer, couper le réseau avant la réponse, renvoyer", "Une seule demande", "Une seule réservation", "M4#5"),
    (L, "P1", "Web", "Deux gestionnaires", "Deux validations simultanées sur le même reste", "Stock disponible limité", "Valider en même temps deux demandes qui dépassent ensemble le disponible", "Une seule passe en entier", "Disponible jamais négatif", ""),
    (N, "P1", "Mobile", "Commercial", "Le mobile reçoit la dotation", "STK-001", "Synchroniser puis ouvrir le stock", "Quantités identiques au web", "Positions identifiées par l'identifiant serveur ; ventes non envoyées déduites", "M3#3"),
])
phase("J1 Journée type", "08h15 Ouverture", "Journée comptable et caisse", "CAI", [
    (N, "P1", "Web", "Gestionnaire, Caissier", "Ouvrir la journée comptable et la caisse comptant", "ORG-001", "Ouvrir la journée de l'agence puis la caisse", "Journée inscriptible, caisse ouverte", "Une seule journée ouverte par agence ; fond de caisse enregistré", ""),
    (L, "P1", "Web, Mobile", "Caissier, Commercial", "Saisie financière sans journée ouverte", "Journée fermée", "Tenter vente comptant, encaissement et dépense", "Refus explicite, ou mise en attente sur mobile", NOTHING, ""),
    (L, "P1", "Web", "Gestionnaire", "Journée un dimanche ou un jour chômé", "Calendrier paramétré", "Tenter d'ouvrir la journée", "Refus ou avertissement conforme au calendrier (lundi à samedi)", "Aucune échéance ni mise attendue ce jour", ""),
])
phase("J1 Journée type", "08h30 à 16h Terrain", "Vente à crédit", "VCR", [
    (N, "P1", "Web, Mobile", "Commercial, Gestionnaire", "Vente à crédit : création, validation, démarrage", "CLI-001, STK-001", "Créer, valider, démarrer", "Crédit en cours avec échéancier", "Stock commercial − quantités (lots les plus anciens) ; une créance ; reste à payer = total ; carnet mis à jour", "W2C#1"),
    (L, "P1", "Web", "Gestionnaire", "Second crédit en cours pour le même client", "VCR-001", "Créer un second crédit", "Refus", NOTHING, "W2C#4"),
    (L, "P1", "Web, Mobile", "Commercial", "Vendre plus que son stock", "STK-001", "Saisir une quantité supérieure au stock commercial", "Refus, hors ligne inclus", NOTHING + " Stock jamais négatif", ""),
    (A, "P1", "Web", "Gestionnaire", "Annuler une vente : aperçu puis exécution", "Crédit démarré", "Voir l'aperçu, exécuter, relancer", "Annulation unique ; la relance ne change rien", "Stock revenu aux mêmes lots ; créance et encaissements contre-passés ; commission retirée", "W2C#3"),
    (D, "P1", "Web", "Commercial", "Annulation en masse réservée à l'administrateur", "Crédit en cours", "Exécuter avec un commercial", "403", NOTHING, "W2C#4"),
    (L, "P2", "Web", "Gestionnaire", "Distribution directe quand la commande est obligatoire", "Paramètre « distribution sur commande seule » actif", "Créer une distribution directe", "Refus mentionnant la commande", STOCK_NONE, "W2C#5"),
    (N, "P1", "Web, Espace client", "Client, Gestionnaire", "Commande client puis distribution", "CLI-001, STK-001", "Passer la commande, l'accepter, distribuer", "Commande servie", "Réservation puis sortie ; une seule vente par commande", ""),
    (L, "P1", "Mobile", "Commercial", "Modifier une vente mobile avant puis après validation", "Vente saisie hors ligne", "Modifier avant synchro, puis tenter après traitement serveur", "Modification permise avant, encadrée après", "Stock commercial identique sur mobile et serveur", ""),
])
phase("J1 Journée type", "08h30 à 16h Terrain", "Vente au comptant", "VCP", [
    (N, "P1", "Web", "Caissier, Magasinier", "Vente comptant, code de vérification, livraison magasin", "CAI-001, ACH-001", "Vendre, vérifier le code, livrer", "Reçu authentique, vente livrée", "À la vente : réservé + ; à la livraison : physique −, réservé revenu ; caisse + montant", "W2P#1"),
    (A, "P1", "Web", "Caissier", "Paiement mixte espèces et Flooz, puis annulation", "CAI-001", "Vendre en deux moyens, annuler avant livraison", "Vente annulée", "Stock revenu ; caisse et compte mobile money contre-passés", "W2P#2"),
    (L, "P1", "Web", "Caissier", "Panier vide, mobile money sans référence, remise non autorisée", "CAI-001", "Tenter chaque saisie", "Refus", STOCK_NONE + " Caisse inchangée", "W2P#3"),
    (L, "P1", "Web", "Magasinier", "Livrer deux fois le même code", "VCP-001", "Vérifier puis livrer à nouveau", "Seconde livraison refusée", "Une seule sortie de stock", ""),
    (L, "P2", "Web", "Caissier", "Montant remis inférieur au total", "CAI-001", "Saisir des paiements dont la somme diffère du total", "Refus", NOTHING, ""),
    (D, "P1", "Web", "Caissier", "Coûts et marges invisibles sur le reçu", "VCP-001", "Imprimer le reçu", "Aucun coût ni marge", "Même règle sur tous les documents remis au client", ""),
])
phase("J1 Journée type", "08h30 à 16h Terrain", "Recouvrement", "REC", [
    (N, "P1", "Web, Mobile", "Commercial", "Encaisser une mise journalière", "VCR-001", "Saisir la mise et imprimer le reçu", "Encaissement enregistré", "Payé + montant, reste − montant ; caisse du commercial + ; carnet et taux de recouvrement à jour ; commission acquise", "W2C#1 W4G#1"),
    (A, "P1", "Web", "Gestionnaire", "Annuler un encaissement", "REC-001", "Annuler la ligne", "Ligne annulée avec motif", "Payé et reste revenus ; caisse et commission contre-passées", "W2C#2"),
    (L, "P1", "Web, Mobile", "Commercial", "Montant nul, négatif ou supérieur au reste", "VCR-001", "Tenter les trois saisies", "Refus", NOTHING, "W2C#4"),
    (A, "P1", "Web, Mobile", "Commercial", "Dernière échéance : crédit soldé", "Reste égal à une mise", "Encaisser le solde", "Crédit soldé", "Reste à zéro ; le client peut reprendre un crédit ; aucune relance", ""),
    (N, "P1", "Mobile", "Commercial", "Encaisser hors ligne puis synchroniser", "Mobile synchronisé", "Couper le réseau, encaisser, rétablir", "Encaissement conservé sur le serveur", "Une seule ligne même après renvoi ; date de saisie conservée", "M1#1"),
])
phase("J1 Journée type", "09h Tontine", "Sessions, packs et adhésions", "TAD", [
    (N, "P1", "Web", "Gestionnaire", "Créer une session et publier un pack du catalogue", "ACH-001, pack au catalogue", "Créer la session, ajouter le pack, fixer prix et mise, publier", "Pack publié à la mise proposée", "Visible web, mobile et espace client ; prix inférieur ou égal au détail ; économie calculée", "W2T#1 W2T#2"),
    (L, "P1", "Web", "Gestionnaire", "Prix de pack nul ou supérieur à la valeur au détail", "Pack au catalogue", "Saisir ces prix", "Refus", "Aucune offre créée", ""),
    (N, "P1", "Web, Mobile", "Gestionnaire, Commercial", "Adhésion à un pack avec droit d'entrée", "TAD-001, CLI-001", "Inscrire le client, confirmer le droit d'entrée, imprimer le reçu", "Membre créé", "Mise égale à celle du pack ; droit d'entrée en caisse ; pack affiché sur fiche web et mobile ; reçu sans part société", "W2T#1"),
    (L, "P1", "Web, Mobile", "Commercial", "Adhésion tardive : manque prévu", "Session proche de la fin", "Inscrire à un pack", "Manque affiché, inscription acceptée", "Même montant que dans le suivi des packs ; mise inchangée", ""),
    (L, "P1", "Web", "Gestionnaire", "Deux adhésions du même client à la session", "TAD-003", "Réinscrire le client", "Refus", "Un seul membre", ""),
    (L, "P1", "Web", "Gestionnaire", "Quota de pack atteint et mise sous le minimum", "Pack à quota 1", "Inscrire un second membre ; inscrire sous la mise minimale", "Refus", "Compteur d'inscrits exact", ""),
    (A, "P1", "Web, Mobile", "Gestionnaire", "Membre à plusieurs packs", "Deux packs publiés", "Inscrire aux deux", "Mise égale à la somme", "Les deux noms affichés ; cotisations réparties entre les packs", ""),
    (A, "P1", "Web", "Gestionnaire", "Changer de pack : montée avec régularisation puis annulation", "Membre ayant cotisé", "Demander, approuver, encaisser, puis annuler l'encaissement", "Nouveau pack puis retour à l'ancien", "Mise, historique et demande cohérents à chaque étape", ""),
    (A, "P2", "Web", "Gestionnaire", "Valider les changements et substitutions", "Demandes en attente", "Ouvrir Validations packs, accepter une, refuser une", "Noms des membres, packs et articles lisibles", AUDIT, ""),
    (L, "P1", "Web", "Gestionnaire", "Substitut sans stock", "Commande pack", "Demander un substitut en rupture", "Refus avec quantité disponible", STOCK_NONE, ""),
    (A, "P2", "Web, Mobile", "Chef de recouvrement, Commercial", "Inscription par le chef puis prise en charge ou refus", "TAD-001", "Inscrire ; côté commercial prendre en charge une, refuser une", "Statuts à jour, motif obligatoire au refus", "Relance après 2 jours sans prise en charge", ""),
    (A, "P2", "Web, Espace client", "Client, Gestionnaire", "Demande d'adhésion depuis l'espace client", "Client avec accès", "Demander l'adhésion, la traiter", "Demande listée avec pack, source client, droit d'entrée", "Membre créé une seule fois à l'acceptation", "W2T#5"),
    (N, "P1", "Web", "Gestionnaire", "Pack à articles au choix : postes, variantes et publication", "TAD-001", "Au catalogue, créer un pack avec un poste à deux articles au même prix tontine ; ajouter l'offre et publier ; puis modifier le pack du catalogue", "Offre publiée avec ses variantes", "L'offre publiée ne change pas quand le catalogue change ; aucun bouton « Personnaliser » sur un pack sans variante", "W2V#2"),
    (L, "P1", "Web", "Gestionnaire", "Variantes à des prix tontine différents", "Pack à variantes", "Publier l'offre ; choisir pour un membre un article absent de la liste", "Publication refusée ; article refusé", "Aucune offre publiée, aucun choix modifié", "W2V#1 W2V#2"),
    (N, "P1", "Web, Mobile, Espace client", "Gestionnaire, Commercial, Client", "Choisir ses articles puis les changer avant la commande", "Offre à variantes publiée", "Inscrire sans ouvrir « Personnaliser », puis inscrire en choisissant ; modifier sur la fiche (web, mobile hors ligne, espace client)", "Défaut enregistré et affiché ; résumé « Riz : … »", "Prix et mise inchangés ; le choix hors ligne arrive à la synchronisation ; le client ne voit ni coût, ni marge, ni part société", "W2V#2 MV#1 CV#1"),
    (N, "P1", "Web", "Gestionnaire", "Commande de clôture et besoins sur l'article choisi", "Membres ayant choisi des articles différents", "Consulter les besoins, clôturer la session, ouvrir les commandes, tenter de changer un choix", "Lignes de commande sur les articles choisis, au montant du pack", "Besoins par article choisi, tous packs suivis ; choix figé après la commande ; substitution possible depuis l'article choisi", "W2V#2"),
    (A, "P2", "Web, Mobile", "Gestionnaire, Commercial", "Deux packs, un seul personnalisé ; changement de pack", "Membre à deux packs", "Personnaliser un pack ; changer l'autre", "Nouveau pack sur ses articles par défaut", "Le choix du premier pack est conservé", ""),
    (A, "P1", "Mobile", "Commercial", "Mise à jour d'un téléphone et reprise des packs existants", "Application précédente avec packs et membres en pack", "Mettre à jour, se reconnecter, synchroniser, ouvrir « Mes packs » et la fiche membre", "Packs rechargés, articles par défaut affichés", "Aucune erreur de synchronisation ; saisies en attente conservées ; anciens membres en pack avec l'article d'origine", "MV#1"),
])
phase("J1 Journée type", "10h à 16h Tontine", "Collectes, commandes et remises", "TCO", [
    (N, "P1", "Web, Mobile", "Commercial", "Collecter deux dates et imprimer le reçu", "TAD-003", "Saisir deux collectes", "Deux collectes, reçus lisibles", "Cotisé + montant ; disponible = cotisé moins part société ; caisse du commercial + ; part société absente du reçu", "W2T#1"),
    (L, "P1", "Web, Mobile", "Commercial", "Montant nul, négatif, au-delà de cinq mises ; mutations non autorisées", "TAD-003", "Tenter chaque saisie", "Refus avec le plafond", NOTHING, "W2T#4"),
    (L, "P1", "Mobile", "Commercial", "Collecte hors ligne : la date de saisie est gardée", "Mobile synchronisé", "Saisir hors ligne, synchroniser le lendemain", "Datée du jour de saisie", "Rattachée au bon mois de part société ; une seule ligne", "M1#3"),
    (N, "P1", "Web, Mobile", "Commercial, Gestionnaire", "Commander dans la limite du disponible", "Membre ayant cotisé", "Composer la commande, fixer la date prévue", "Commande avec code de reçu", "Montant ≤ disponible ; reliquat exact ; aucun stock sorti ; besoins articles à jour", "W2B#1"),
    (A, "P1", "Web", "Gestionnaire", "Changer la date prévue puis annuler la commande", "TCO-004", "Modifier la date, annuler", "Membre libéré", STOCK_NONE + " Disponible rétabli ; pilotage des livraisons à jour", "W2B#1"),
    (N, "P1", "Web, Mobile", "Magasinier, Commercial", "Demande de sortie, puis remise au client", "TCO-004", "Créer la demande de stock tontine, servir, remettre", "Livraison faite, reçu pack", "Stock tontine du commercial − ; vente tontine soldée ; reliquat au compte client, ou espèces seulement si mise ≥ 200 ; une seule fois", ""),
    (L, "P1", "Web, Mobile", "Commercial", "Remise d'un pack à mise 100 puis à mise 200", "Deux membres pack", "Remettre avec un surplus", "Mise 100 : aucune espèce ; mise 200 : surplus au-delà du prix en espèces", "Trésorerie − espèces ; compte client + le reste ; total égal au disponible", ""),
    (A, "P1", "Web", "Commercial", "Crédit en retard réglé d'abord à la remise", "Membre avec crédit en retard", "Lancer la remise", "Aperçu du retard puis remise", "Crédit diminué d'autant ; reliquat calculé après", "W2O#1 M3#1"),
    (D, "P1", "Web, Mobile", "Commercial", "Annulations interdites après remise", "Livraison faite", "Annuler sans motif, puis avec un commercial ; aperçu sans session", "Refus", "Livraison, stock et comptes inchangés", "W2O#2 W2O#3 M3#4"),
    (A, "P1", "Web", "Gestionnaire", "Session supplémentaire : clôture, saisie refusée, réouverture, solde sans livraison", "Session avec membres", "Clôturer, collecter, rouvrir, solder", "Saisie refusée sur session close", "Aucune collecte ajoutée ; solde sans livraison crédite le compte client", "W2T#3"),
    (A, "P2", "Web, Espace client", "Client", "Le client consulte sessions, packs et cotisations", "TCO-001", "Ouvrir la tontine dans l'espace client", "Ses seules données, solde net", "Aucune part société ; accès au back-office refusé", "C2#1 C2#2"),
])
phase("J1 Journée type", "Toute la journée", "Mobile, hors ligne et synchronisation", "MOB", [
    (N, "P1", "Mobile", "Commercial", "Première synchronisation puis différentiel", "Appareil enregistré", "Capacités, chargement initial, envoi, différentiel", "Données identiques au serveur", "Identifiants permanents ; renvoi sans doublon", "M4#2"),
    (L, "P1", "Mobile", "Commercial", "Renouvellement local refusé puis autre saisie", "Client dormant", "Renouveler hors ligne, saisir une vente, synchroniser", "Refus signalé", "Anomalie créée ; aucune donnée perdue", "M4#3"),
    (L, "P1", "Mobile", "Commercial", "Serveur sans synchronisation v2", "API v2 indisponible", "Synchroniser", "Erreur affichée", "Aucune écriture par un chemin v1 ; file conservée", "M4#4"),
    (D, "P1", "Mobile, API", "Commercial, anonyme", "Droits de l'API mobile", "SOC-002", "Appeler sans session, puis des routes gestionnaire", "Refus", NOTHING, "M4#1 M1#2"),
    (L, "P1", "Mobile", "Commercial", "Fermer l'application avec une file en attente", "Saisies hors ligne", "Tuer l'application, redémarrer l'appareil, rouvrir", "File intacte puis envoyée", "Aucune perte ni doublon", ""),
    (L, "P1", "Mobile", "Commercial", "Mise à jour de l'APK avec données non synchronisées", "Ancienne version installée", "Installer la nouvelle par-dessus", "Migration locale réussie", "File, clients, stock et caisse intacts", ""),
    (L, "P2", "Mobile", "Commercial", "Horloge du téléphone fausse", "Mobile synchronisé", "Avancer la date d'un jour, saisir, synchroniser", "Saisie acceptée ou refusée clairement", "Pas d'écriture sur une journée close", ""),
])
phase("J1 Journée type", "16h30 Retour", "Chef de recouvrement et remises d'espèces", "RCV", [
    (N, "P1", "Web, Mobile", "Chef de recouvrement", "Planifier la tournée, emporter le paquet hors ligne, clôturer, rapport PDF", "Crédits en retard", "Tableau, plan, paquet, contrôles, clôture", "Plan clos, PDF", "Contacts et contrôles remontés ; " + AUDIT, "W3C#1 M2#1"),
    (A, "P2", "Web", "Chef de recouvrement", "Registre des écarts de carnet et rapports", "RCV-001", "Consulter registre, rapports et taux du mois", "Chiffres cohérents avec les encaissements", "Aucune écriture", "W3C#2"),
    (N, "P1", "Mobile", "Chef de recouvrement", "Espace chef complet et file unique", "Appareil chef", "Ouvrir le hub, saisir un contact, synchroniser deux fois", "Onglets accessibles ; contact unique", "Accusé rejoué sans doublon", "M5#2 M7#2"),
    (D, "P1", "Web, Mobile", "Commercial", "Un commercial n'accède pas aux outils du chef", "SOC-002", "Ouvrir plans, écarts, paquet hors ligne et clôture de crédit", "Refus", NOTHING, "W3C#3 M2#2 M5#1"),
    (A, "P1", "Web", "Chef de recouvrement, Secrétaire", "Bordereaux : liste, accès limité, pas d'auto-validation", "Bordereau soumis", "Ouvrir les routes ; tenter de valider son propre bordereau", "Liste visible ; validation refusée ; reçu d'autrui invisible", "Trésorerie inchangée", "W3R#1 W3R#2 W3R#3"),
    (L, "P1", "Web", "Secrétaire", "Remise déclarée à zéro, écart sans note", "Bordereau soumis", "Déclarer zéro, puis un écart sans note", "Refus", "Trésorerie inchangée", "W3R#4 W3R#5"),
    (N, "P1", "Web", "Secrétaire, Caissier", "Remise des espèces du commercial avec écart justifié", "Encaissements du jour", "Compter, déclarer, justifier l'écart, valider", "Remise validée", "Coffre + compté ; manquant ou surplus créé en dette ; solde du commercial à zéro", ""),
])
phase("J1 Journée type", "17h Clôture", "Dépenses et clôture de journée", "CLO", [
    (N, "P1", "Web", "Gestionnaire", "Saisir et payer une dépense puis l'annuler", "CAI-001", "Créer, payer, annuler", "Dépense tracée puis annulée", "Trésorerie − puis + ; état du jour exact", "W2F#1"),
    (L, "P1", "Web", "Gestionnaire, Commercial", "Montant de dépense invalide ; finance interdite au commercial", "CAI-001", "Saisir zéro ou négatif ; ouvrir la finance avec un commercial", "Refus", NOTHING, "W2F#3"),
    (N, "P1", "Web", "Caissier, Gestionnaire", "Fermer la caisse puis la journée", "Toutes les saisies faites", "Compter, fermer la caisse, fermer la journée", "Journée close avec totaux", "Total journée = ventes comptant + encaissements + tontine + droits − dépenses ; plus aucune saisie datée de ce jour", ""),
    (L, "P1", "Web, Mobile", "Commercial", "Saisie mobile arrivant après la clôture", "CLO-003", "Synchroniser une saisie de la veille", "Traitement explicite (rattachement ou refus)", "Rien de perdu ; totaux de la journée close inchangés", ""),
    (N, "P1", "Web", "Gestionnaire", "Rapprochement du soir", "CLO-003", "Comparer stock, caisse, créances, tontine avec les saisies du jour", "Aucun écart inexpliqué", "Magasin + commerciaux = stock initial + réceptions − sorties clients", ""),
])
phase("S1 à S4 Mois", "Chaque semaine", "Inter-agences et inventaires", "INV", [
    (N, "P1", "Web", "Gestionnaire", "Transfert entre agences avec bon PDF", "ORG-002, stock", "Expédier puis réceptionner", "Transfert reçu", "Source −, destination + ; rien ne disparaît", "W1T#1"),
    (A, "P1", "Web", "Gestionnaire", "Transfert avec écart à l'arrivée", "ORG-002", "Compter moins que l'expédié", "Écart tracé", "Source − expédié ; destination + compté", "W1T#2"),
    (L, "P1", "Web", "Gestionnaire, Commercial", "Transfert vers soi-même, au-delà du stock, ou par un commercial", "Stock", "Tenter les trois", "Refus", STOCK_NONE, "W1T#5"),
    (N, "P1", "Web", "Magasinier", "Inventaire avec gel des mouvements", "Stock", "Créer l'inventaire gelé, tenter une sortie, compter, approuver, exporter", "Sortie refusée pendant le gel", "Ajustements = écarts comptés ; exports PDF et XLSX exacts", "W1T#3"),
    (N, "P1", "Web", "Gestionnaire", "Arrêté de la période de stock", "Fin de semaine ou de mois", "Vérifier la liste, la valorisation, exporter", "Exports cohérents", "Valorisation = somme des lots restants", "W1T#4"),
])
phase("S1 à S4 Mois", "Jours suivants", "Vie des clients et des crédits", "VIE", [
    (A, "P1", "Web, Mobile", "Commercial, Gestionnaire", "Crédit en retard : alertes et suivi", "Crédit non payé 3 jours", "Avancer les jours sans encaisser", "Retard visible partout avec le même montant", "Cloche, tournée et rapport cohérents ; dimanche non compté", ""),
    (A, "P2", "Web", "Gestionnaire", "Bascule d'exercice : client dormant, renouvellement, archivage", "Horloge de test", "Basculer, renouveler, prévisualiser puis archiver", "Dormant puis actif ; archive propre", "Client archivé absent du mobile après synchronisation ; historique conservé", "W0C#2"),
    (N, "P1", "Espace client", "Client", "Inscription par code, code secret, connexion, tableau de bord", "Client créé ou nouveau", "Téléphone, code reçu, code secret, connexion (mobile et bureau)", "Tableau de bord affiché", "Règles d'âge et de préfixe identiques au back-office", "C1#1 C4#1 C5#1"),
    (L, "P1", "Espace client", "Anonyme, Client", "Code secret faux et pages sans session", "VIE-003", "Saisir un mauvais code ; ouvrir le tableau sans session", "Refus", "Aucune donnée exposée", "C1#2"),
    (A, "P3", "Espace client", "Client, anonyme", "Substituts dans le panier", "ACH-007", "Consulter un article en rupture, avec et sans session", "Substituts visibles pour le client seul", "Panier utilisable", "C3#1 C3#2"),
    (A, "P1", "Espace client", "Client", "Paiement en ligne d'une échéance", "Crédit en cours", "Payer via PayGate (bouchon) ; rejouer le retour", "Paiement pris une fois", "Créance −, trésorerie + une seule fois", ""),
])
phase("Fin de mois", "J26 à J30", "Clôture comptable et paie", "FDM", [
    (N, "P1", "Web", "Gestionnaire", "Commerciaux ouverts, clôture mensuelle, exercice, jours chômés", "Mois d'activité saisi", "Ouvrir les vues, ajouter puis retirer un jour chômé", "Aucun commercial oublié", "Jour chômé retiré des attentes", "W2F#2"),
    (L, "P1", "Web", "Gestionnaire", "Clôturer un mois avec une journée ouverte ou un bordereau en attente", "Élément en attente", "Lancer la clôture", "Blocage avec la liste", "Aucune écriture de clôture partielle", ""),
    (N, "P1", "Web", "Gestionnaire", "Barème de commission et préparation de la paie", "Encaissements du mois", "Créer, activer le barème, voir l'historique, préparer la paie", "Bulletins calculés", "Commission = encaissements du mois selon le barème ; annulations déduites", "W3P#1"),
    (A, "P1", "Web, Mobile", "Commercial, Gestionnaire", "Avance sur salaire jusqu'à 50 %", "Contrat actif", "Demander, approuver ; renvoyer la demande", "Une seule avance", "Retenue sur le bulletin ; trésorerie − une fois", "W3P#2 M6#2"),
    (L, "P1", "Web", "Gestionnaire, Commercial", "Avance au-delà de 50 % ; isolation des paies", "Contrat actif", "Demander 60 % ; un commercial ouvre la paie d'un autre", "Refus", "Aucune avance ni bulletin modifié", "W3P#3"),
    (N, "P2", "Web, Mobile", "Commercial", "Consulter son profil et sa rémunération", "Paie préparée", "Ouvrir son profil, puis le bulletin d'autrui", "Ses données seulement", "Aucune fuite", "W3P#4 M6#1 W3P#5"),
    (N, "P1", "Web", "Gestionnaire", "Clôturer la paie puis tenter de la modifier", "FDM-003", "Clôturer, payer, annuler un encaissement du mois", "Bulletin figé", "Correction reportée au mois suivant", ""),
    (L, "P1", "Web", "Gestionnaire", "Départ d'un agent : solde de tout compte", "Agent avec dettes et avance", "Lancer la sortie", "Solde calculé", "Dettes et surplus compensés ; comptes et stock soldés", ""),
])
phase("Fin de mois", "J30", "Rapports, pilotage et assistant", "RAP", [
    (N, "P1", "Web", "Gestionnaire", "Tableau de pilotage, indicateurs croisés, portefeuille PDF", "Mois saisi", "Ouvrir et exporter", "Chiffres égaux à la somme des saisies", "Aucune écriture", "W4R#1"),
    (A, "P2", "Web", "Gestionnaire", "Rapports mensuels et archives du jour", "Mois saisi", "Consulter, relancer, lister les PDF", "Rapports disponibles", "Une relance ne duplique pas", "W4R#2"),
    (N, "P2", "Web", "Gestionnaire", "Indicateurs, tendances et retards", "Mois saisi", "Parcourir le tableau et les tendances", "Cohérents avec le recouvrement", "Retard identique à VIE-001", "W4B#1 W4B#2"),
    (A, "P3", "Web", "Administrateur", "Assistant Elykia IA : santé, schéma, conversation", "Fournisseur bouchon", "Ouvrir l'administration, poser une question", "Réponse et conversation conservées", "Aucune écriture métier", "W4I#1"),
    (D, "P1", "Web", "Commercial", "Rapports, BI et assistant interdits au commercial", "SOC-002", "Ouvrir chacun", "403", "Aucune donnée exposée", "W4R#3 W4B#3 W4I#2"),
    (N, "P2", "Web", "Gestionnaire", "Bilan des packs et besoins", "Membres en pack", "Consulter, exporter Excel et PDF, lire les besoins du lendemain", "Exports exacts", "Une ligne de besoin par article et par jour ; marge visible aux seuls ayants droit", ""),
])
phase("Clôture de campagne", "Dernier jour", "Chaîne complète et contrôle global", "FIN", [
    (N, "P1", "Web", "Plusieurs", "Chaîne complète : client, stock, commercial, crédit, recouvrement, caisse", "Base propre", "Dérouler la chaîne d'un bout à l'autre", "Chaque maillon visible à l'écran", "Invariants vérifiés après chaque étape", "W4G#1"),
    (N, "P1", "Web", "Testeur", "Équilibre du mois", "Tout le mois saisi", "Rapprocher stock, créances, comptes clients, tontine, trésorerie, paie", "Aucun écart inexpliqué", "Stock initial + achats − ventes = magasin + commerciaux ; créances = ventes − encaissements ; trésorerie = entrées − sorties", ""),
    (L, "P1", "Web, Mobile", "Plusieurs", "Coupure du serveur pendant une saisie", "Saisie en cours", "Arrêter puis relancer le serveur", "Opération entière ou absente", "Aucune écriture partielle", ""),
])

# Compléments : écrans et parcours sans scénario automatisé, ajoutés à la fin de leur bloc.
def more(prefix, cases):
    next(p for p in PHASES if p[3] == prefix)[4].extend(cases)


def new(kind, prio, channel, role, title, pre, steps, expected, cascade):
    return (kind, prio, channel, role, title, pre, steps, expected, cascade, "")


more("SOC", [
    new(A, "P1", "Web, Mobile", "Tous", "Changer son mot de passe", "SOC-002", "Changer, se reconnecter avec l'ancien puis le nouveau", "Ancien refusé, nouveau accepté", "File mobile conservée"),
    new(L, "P1", "Web, Mobile", "Tous", "Session expirée pendant une saisie", "SOC-002", "Laisser expirer puis valider un formulaire", "Reconnexion demandée", "Aucune écriture partielle ni doublon"),
    new(D, "P1", "Web", "Administrateur", "Retirer un droit à un profil", "SOC-002", "Retirer la permission, reconnecter l'utilisateur, tenter l'action", "Menu masqué et API refusée", "Autres droits inchangés"),
    new(L, "P2", "Web", "Administrateur", "Licence proche de l'échéance ou expirée", "Licence de test", "Avancer l'horloge jusqu'à l'échéance", "Avertissement puis blocage annoncé", "Aucune donnée perdue"),
])
more("ORG", [
    new(A, "P1", "Web, Mobile", "Gestionnaire", "Réaffecter les clients d'un commercial à un autre", "Deux commerciaux avec clients, crédits et tontine", "Réaffecter puis synchroniser les deux mobiles", "Portefeuille déplacé ; ancien portefeuille consultable", "Crédits, tontine et encaissements suivent sans double compte ; stock reste à son détenteur"),
    new(L, "P1", "Web", "Gestionnaire", "Supprimer une agence, une localité ou un article utilisé", "Élément référencé", "Tenter la suppression", "Refus ou désactivation", "Historique intact"),
    new(A, "P3", "Web", "Gestionnaire", "Équipes : composer et consulter", "ORG-001", "Créer une équipe, affecter des agents", "Équipe visible", "Objectifs et rapports par équipe cohérents"),
])
more("CLI", [
    new(N, "P1", "Espace client, Web", "Client, Secrétaire", "Valider une inscription venue de l'espace client", "Inscription en attente", "Ouvrir la file des inscriptions, valider puis en rejeter une", "Client actif ou rejeté", "Commercial affecté ; notification au client ; aucun doublon"),
    new(A, "P1", "Web", "Gestionnaire", "Activer le compte de collecte d'un client", "CLI-001", "Créer puis activer le compte", "Compte actif à zéro", "Un seul compte par client"),
    new(A, "P1", "Mobile", "Commercial", "Créer et modifier un client hors ligne", "Mobile synchronisé", "Créer avec photos sans réseau, modifier, synchroniser", "Une fiche complète sur le serveur", "Photos et position reçues ; vente saisie entre-temps rattachée au bon client"),
    new(L, "P2", "Web", "Gestionnaire", "Modification du même client par deux postes", "CLI-001", "Ouvrir deux fois, enregistrer l'une puis l'autre", "Conflit signalé ou dernière valeur tracée", "Aucun champ effacé en silence"),
])
more("ACH", [
    new(A, "P1", "Web", "Gestionnaire", "Changer le prix d'achat ou de vente d'un article", "Article en stock", "Modifier le prix puis réceptionner et vendre", "Nouveau prix sur les nouvelles opérations", "Lots anciens gardent leur coût ; ventes et commandes passées inchangées"),
    new(A, "P2", "Web, Mobile, Espace client", "Gestionnaire", "Désactiver un article", "Article en stock et dans un pack", "Désactiver", "Plus proposé à la vente", "Stock existant visible ; packs concernés signalés"),
    new(A, "P2", "Web", "Magasinier", "Écriture manuelle de stock (perte, casse, correction)", "Stock", "Passer une sortie avec motif", "Mouvement tracé", "Magasin et lots diminués d'autant ; valorisation à jour"),
])
more("STK", [
    new(A, "P1", "Web, Mobile", "Gestionnaire", "Refuser ou annuler une demande de stock", "Demande soumise", "Refuser avec motif ; annuler une demande validée", "Statuts à jour", "Réservation relâchée ; notification au commercial"),
    new(N, "P1", "Web, Mobile", "Commercial, Magasinier", "Demande de stock tontine et remise", "ACH-001, session tontine ouverte", "Demander, valider, remettre", "Stock tontine du commercial crédité", "Magasin − ; stock tontine + ; stock crédit inchangé"),
    new(L, "P1", "Web", "Gestionnaire", "Commercial suspendu détenant du stock", "Stock commercial", "Suspendre puis organiser le retour", "Plus de nouvelle dotation ; retour possible", "Aucune quantité perdue"),
])
more("CAI", [
    new(A, "P2", "Web", "Caissier", "Fermer puis rouvrir la caisse dans la journée", "CAI-001", "Fermer, rouvrir, vendre", "Deux sessions de caisse tracées", "Total du jour égal à la somme des sessions"),
    new(L, "P1", "Web", "Caissier", "Fermeture de caisse avec écart", "Ventes du jour", "Saisir un montant compté différent", "Écart demandé avec justification", "Manquant ou surplus tracé ; trésorerie égale au compté"),
])
more("VCR", [
    new(A, "P1", "Web, Mobile", "Commercial", "Vente à crédit avec avance à la signature", "CLI-001, STK-001", "Créer avec une avance", "Reste = total − avance", "Caisse + avance une seule fois"),
    new(L, "P1", "Web", "Gestionnaire", "Plafond de crédit et client en retard", "Client en retard", "Créer un nouveau crédit", "Refus ou autorisation explicite", NOTHING),
    new(A, "P1", "Web, Mobile", "Commercial", "Retour de marchandise après vente", "Crédit démarré", "Enregistrer le retour d'un article", "Créance ajustée", "Stock commercial + ; montant déjà payé traité (compte client ou remboursement)"),
    new(L, "P1", "Web", "Gestionnaire", "Commande client refusée ou annulée", "Commande en attente", "Refuser, puis annuler une acceptée", "Statuts à jour", "Réservation relâchée ; client informé"),
])
more("VCP", [
    new(A, "P2", "Web", "Caissier", "Vente comptant avec remise autorisée", "Droit de remise", "Appliquer une remise", "Total réduit, motif enregistré", "Caisse = total remisé"),
    new(A, "P2", "Web", "Administrateur", "Numéros et frais de retrait mobile money", "Configuration", "Configurer un numéro et des frais, vendre en Flooz", "Frais appliqués selon la règle", "Compte mobile money crédité du bon montant"),
    new(L, "P1", "Web", "Magasinier", "Vente réservée mais jamais retirée", "Vente comptant payée", "Laisser passer plusieurs jours puis annuler", "Annulation tracée", "Réservation relâchée ; argent remboursé ou porté au compte"),
])
more("REC", [
    new(A, "P1", "Web, Mobile", "Commercial", "Versement couvrant plusieurs mises", "VCR-001", "Encaisser trois mises d'un coup", "Trois jours couverts", "Reste exact ; retard effacé"),
    new(L, "P1", "Mobile", "Deux commerciaux", "Encaissement d'un client réaffecté pendant le hors ligne", "Réaffectation faite", "L'ancien commercial synchronise sa saisie", "Traitement explicite", "Argent rattaché à celui qui l'a reçu ; aucune perte"),
    new(L, "P1", "Mobile", "Commercial", "Encaissement refusé par le serveur à la synchronisation", "Crédit annulé entre-temps", "Synchroniser", "Erreur visible dans les erreurs de synchro", "Saisie conservée jusqu'à traitement ; caisse mobile cohérente"),
    new(N, "P1", "Mobile", "Commercial", "Ma caisse du jour", "Encaissements du jour", "Ouvrir Ma caisse", "Total = reçus du jour", "Égal au solde attendu côté web"),
    new(L, "P2", "Mobile", "Commercial", "Imprimante absente au moment du reçu", "Bluetooth coupé", "Encaisser et imprimer, puis réimprimer", "Opération gardée, réimpression possible", "Pas de second encaissement"),
])
more("TAD", [
    new(A, "P2", "Web, Mobile", "Gestionnaire", "Modifier la mise en cours de session", "Membre ayant cotisé", "Choisir « à partir de maintenant » puis « rétroactif »", "Historique de mise conservé", "Part société recalculée selon le choix ; disponible exact"),
    new(L, "P2", "Web", "Gestionnaire", "Pack hors période ou hors agence", "Pack daté et limité", "Inscrire hors dates puis d'une autre agence", "Refus avec motif", "Aucun membre créé"),
    new(A, "P2", "Web", "Gestionnaire", "Reprendre les packs sur la nouvelle édition", "Ancienne session", "Reprendre, ajuster, publier", "Copies en brouillon", "Ancienne édition inchangée"),
])
more("TCO", [
    new(A, "P1", "Web", "Gestionnaire", "Part société : réajustement et contrôle", "Mode autorisant le réajustement", "Saisir un montant, valider côté contrôle", "Montant retenu après validation", "Disponible et plafond recalculés ; historique"),
    new(A, "P1", "Web", "Gestionnaire", "Contrôle de carnet et écart", "Membre avec carnet papier", "Saisir des montants différents", "Écart listé", "Dette ou correction tracée ; solde exact"),
    new(A, "P2", "Web", "Administrateur", "Annulation et remise à zéro de collectes", "Collectes saisies", "Demander avec motif, approuver", "Collectes annulées", "Cotisé, disponible, caisse et commission contre-passés"),
    new(N, "P1", "Web", "Gestionnaire", "Clôturer la session annuelle", "Toutes les remises traitées", "Lancer les contrôles de clôture puis clôturer", "Blocages listés puis session close", "Soldes non livrés au compte client ; plus aucune saisie"),
])
more("MOB", [
    new(L, "P1", "Mobile", "Commercial", "Réseau très lent ou coupé au milieu d'un envoi", "File de 20 saisies", "Couper pendant l'envoi puis relancer", "Reprise sans doublon", "Nombre de lignes serveur égal aux saisies"),
    new(D, "P1", "Mobile, Web", "Administrateur", "Restriction à un appareil autorisé", "Restriction activée", "Se connecter depuis un autre téléphone", "Refus", "Appareil d'origine toujours accepté"),
    new(L, "P2", "Mobile", "Commercial", "Deux commerciaux sur le même téléphone", "Deux comptes", "Se déconnecter avec une file, connecter l'autre", "Données cloisonnées", "File du premier conservée et envoyée sous son nom"),
])
more("RCV", [
    new(A, "P1", "Web", "Gestionnaire", "Régler une dette de manquant d'un commercial", "Manquant créé", "Encaisser en plusieurs fois", "Dette soldée", "Trésorerie + ; reste dû exact"),
    new(A, "P2", "Web", "Gestionnaire", "Surplus de caisse : restitution ou compensation", "Surplus créé", "Restituer puis compenser un manquant", "Surplus consommé une fois", "Trésorerie cohérente"),
])
more("CLO", [
    new(A, "P1", "Web", "Gestionnaire", "Dépôt en banque ou transfert entre caisses", "Coffre approvisionné", "Enregistrer le dépôt", "Deux mouvements liés", "Total trésorerie inchangé ; coffre − banque +"),
    new(N, "P2", "Web", "Gestionnaire", "Cloche, historique et audit du jour", "Journée saisie", "Parcourir notifications et historique", "Chaque opération sensible est tracée", "Acteur, heure et agence exacts ; lien vers le bon écran"),
])
more("FDM", [
    new(A, "P1", "Web", "Gestionnaire", "Commission du chef de recouvrement", "Encaissements terrain", "Préparer sa paie", "Commission calculée", "Aucun double compte avec celle du commercial"),
    new(L, "P1", "Web", "Gestionnaire", "Préparer deux fois la paie du même mois", "Paie préparée", "Relancer la préparation", "Recalcul sans doublon", "Un bulletin par agent ; avances retenues une fois"),
])
more("FIN", [
    new(L, "P1", "Web, Mobile", "Plusieurs", "Montée en charge d'une journée réelle", "Volumes de production copiés anonymisés", "Faire saisir plusieurs commerciaux en même temps", "Temps de réponse acceptables", "Aucun verrou bloquant ni erreur 500"),
    new(L, "P1", "Serveur", "Testeur", "Sauvegarde puis restauration", "Base de campagne", "Sauvegarder, restaurer sur une autre base, comparer", "Totaux identiques", "Fichiers et photos compris"),
])


HEAD = ["ID", "Période", "Moment", "Module", "Type", "Priorité", "Canal", "Rôle", "Titre", "Préconditions",
        "Étapes", "Résultat attendu", "Effets en cascade et intégrité à contrôler", "Scénarios e2e repris",
        "Résultat", "Date", "Testeur", "Anomalie / commentaire"]
WIDTHS = [10, 17, 17, 24, 11, 8, 13, 17, 40, 24, 40, 30, 55, 16, 12, 11, 11, 30]
THIN = Side(style="thin", color="C9CED6")
BORDER = Border(left=THIN, right=THIN, top=THIN, bottom=THIN)


def sheet(wb, title, head, widths, rows, status_col=None):
    ws = wb.create_sheet(title)
    ws.append(head)
    for row in rows:
        ws.append(row)
    for i, width in enumerate(widths, 1):
        ws.column_dimensions[openpyxl.utils.get_column_letter(i)].width = width
    for r, row in enumerate(ws.iter_rows(), 1):
        for cell in row:
            cell.alignment = Alignment(wrap_text=True, vertical="top")
            cell.border = BORDER
            if r == 1:
                cell.font = Font(bold=True, color="FFFFFF")
                cell.fill = PatternFill("solid", fgColor="1F3864")
    ws.freeze_panes = "B2"
    ws.auto_filter.ref = ws.dimensions
    ws.page_setup.orientation = "landscape"
    ws.page_setup.fitToWidth, ws.page_setup.fitToHeight = 1, 0
    ws.sheet_properties.pageSetUpPr.fitToPage = True
    ws.print_title_rows = "1:1"
    if status_col and rows:
        dv = DataValidation(type="list", formula1='"OK,KO,Bloqué,Non applicable"', allow_blank=True)
        ws.add_data_validation(dv)
        dv.add(f"{status_col}2:{status_col}{len(rows) + 1}")
    return ws


def app_screens():
    """Écrans réellement présents dans les trois applications."""
    web = {"w:" + p.name for p in (ROOT / "frontend/src/app/features").iterdir() if p.is_dir()}
    mobile = {"m:" + p.name[:-len(".page.ts")] for p in (ROOT / "mobile/src/app").rglob("*.page.ts")}
    routes = (ROOT / "customer-space/src/app/app.routes.ts").read_text(encoding="utf-8")
    customer = {"c:" + r for r in re.findall(r"path: '([^']+)'", routes) if r != "**"}
    return web | mobile | customer


def parcours_rows():
    screens, seen, rows = app_screens(), {}, []
    for code, title, proof, steps in PARCOURS:
        for number, (channel, role, action, expected, check, used) in enumerate(steps, 1):
            step_id = f"{code}-{number:02d}"
            for screen in used.split():
                if screen not in screens:
                    sys.exit(f"{step_id} : écran inconnu {screen}")
                seen.setdefault(screen, []).append(step_id)
            rows.append([step_id, f"{code} — {title}", channel, role, action, expected, check, "", "", "", ""])
    missing = sorted(screens - set(seen))
    if missing:
        sys.exit("Écrans sans parcours : " + ", ".join(missing))
    return rows, seen


def main():
    journey, seen = parcours_rows()
    tests = e2e_tests()
    rows, covered = [], {}
    for period, moment, module, prefix, cases in PHASES:
        for number, case in enumerate(cases, 1):
            kind, prio, channel, role, title, pre, steps, expected, cascade, sources = case
            case_id = f"{prefix}-{number:03d}"
            for key in sources.split():
                if key not in tests:
                    sys.exit(f"{case_id} : scénario inconnu {key}")
                covered.setdefault(key, []).append(case_id)
            rows.append([case_id, period, moment, module, kind, prio, channel, role, title, pre, steps, expected,
                         cascade, sources or "Nouveau", "", "", "", ""])
    missing = sorted(set(tests) - set(covered))
    if missing:
        sys.exit("Scénarios e2e non repris : " + ", ".join(f"{k} ({tests[k][1]})" for k in missing))

    wb = openpyxl.Workbook()
    wb.remove(wb.active)

    guide = [
        ["Principe", "1. Dérouler la feuille Parcours (flux complets entre web, mobile et espace client). "
                     "2. Dérouler la feuille Campagne (cas unitaires, alternatifs, limites et droits)."],
        ["Parcours", "Une étape n'est OK que si elle se voit aussi sur le canal suivant. Au premier KO, marquer Bloqué la suite du parcours."],
        ["Matériel", "Un navigateur (web), un téléphone avec l'application et une imprimante, un second téléphone ou navigateur pour l'espace client."],
        ["Journée puis mois", "J0 mise en service, J1 journée type, semaines 1 à 4, fin de mois, clôture de campagne."],
        ["Règle de validation", "Un cas est OK seulement si le résultat attendu ET tous les effets en cascade sont vérifiés."],
        ["Relevé avant / après", "Avant chaque opération, noter stock, créance, caisse, compte client et tontine concernés ; comparer après."],
        ["Bloqué", "Si un cas d'un bloc échoue, marquer Bloqué les cas qui dépendent de ses données et noter l'identifiant bloquant."],
        ["Priorité", "P1 bloque la mise en production ; P2 à corriger avant généralisation ; P3 confort."],
        ["Environnement", "Recette avec une base dédiée, jamais la production. Profil e2e-system pour l'horloge, les codes et le paiement simulés."],
        ["Comptes", "Comptes de test du jeu e2e (gestionnaire, magasinier, commercial, secrétaire, chef de recouvrement, administrateur). Aucun mot de passe dans ce cahier."],
        ["Couverture e2e", f"{len(tests)} scénarios automatisés repris, voir Traçabilité e2e."],
        ["Limite", "« Nouveau » : cas ajouté, sans équivalent automatisé. Son résultat attendu est à confirmer par le métier en cas de doute."],
    ]
    sheet(wb, "Mode d'emploi", ["Sujet", "Consigne"], [24, 120], guide)

    summary = [[p] for p in dict.fromkeys(r[1] for r in rows)]
    ws = sheet(wb, "Synthèse", ["Période", "Cas", "P1", "OK", "KO", "Bloqué", "Reste"], [28, 10, 10, 10, 10, 10, 10], summary)
    last = len(rows) + 1
    rng = lambda col: f"Campagne!${col}$2:${col}${last}"
    for i in range(2, len(summary) + 2):
        ws[f"B{i}"] = f"=COUNTIF({rng('B')},A{i})"
        ws[f"C{i}"] = f'=COUNTIFS({rng("B")},A{i},{rng("F")},"P1")'
        for col, label in (("D", "OK"), ("E", "KO"), ("F", "Bloqué")):
            ws[f"{col}{i}"] = f'=COUNTIFS({rng("B")},A{i},{rng("O")},"{label}")'
        ws[f"G{i}"] = f'=B{i}-D{i}-E{i}-F{i}-COUNTIFS({rng("B")},A{i},{rng("O")},"Non applicable")'
    total = len(summary) + 2
    ws.append(["Total"] + [f"=SUM({c}2:{c}{total - 1})" for c in "BCDEFG"])
    for cell in ws[total]:
        cell.font, cell.border = Font(bold=True), BORDER

    sheet(wb, "Parcours",
          ["Étape", "Parcours", "Canal", "Rôle", "Action", "Résultat attendu", "Contrôle après l'étape",
           "Résultat", "Date", "Testeur", "Anomalie / commentaire"],
          [9, 34, 13, 18, 52, 32, 55, 12, 11, 11, 30], journey, status_col="H")
    wb.move_sheet("Parcours", offset=-(len(wb.sheetnames) - 2))
    sheet(wb, "Exécutions", ["Date", "Source", "Scénario", "Résultat", "Cause ou anomalie", "Suite"],
          [12, 30, 70, 14, 60, 24], EXECUTIONS)
    summary_ws = wb["Synthèse"]
    summary_ws.append([])
    summary_ws.append(["Parcours", "Étapes", "", "OK", "KO", "Bloqué", "Reste"])
    for cell in summary_ws[summary_ws.max_row]:
        cell.font = Font(bold=True)
    end = len(journey) + 1
    col = lambda c: f"Parcours!${c}$2:${c}${end}"
    for code, title, _, parts in PARCOURS:
        i = summary_ws.max_row + 1
        label = f"{code} — {title}"
        summary_ws.append([label, f"=COUNTIF({col('B')},A{i})", "",
                           *[f'=COUNTIFS({col("B")},A{i},{col("H")},"{v}")' for v in ("OK", "KO", "Bloqué")],
                           f'=B{i}-D{i}-E{i}-F{i}-COUNTIFS({col("B")},A{i},{col("H")},"Non applicable")'])
        for cell in summary_ws[i]:
            cell.alignment, cell.border = Alignment(wrap_text=True, vertical="top"), BORDER
    summary_ws.column_dimensions["A"].width = 70

    sheet(wb, "Couverture écrans", ["Application", "Écran", "Étapes des parcours"], [16, 32, 110],
          [[{"w": "Web", "m": "Mobile", "c": "Espace client"}[k[0]], k[2:], ", ".join(v)]
           for k, v in sorted(seen.items())])

    dataset = [
        ["Agences", "2 (une principale, une seconde pour les transferts et le cloisonnement)", ""],
        ["Utilisateurs", "1 gestionnaire, 1 magasinier, 2 commerciaux, 1 secrétaire, 1 caissier, 1 chef de recouvrement, 1 administrateur", ""],
        ["Clients", "10, dont 1 dormant, 1 en retard, 1 avec accès à l'espace client", ""],
        ["Articles", "10, dont 2 du même type pour les substituts et 1 volontairement en rupture", ""],
        ["Stock initial", "Entré uniquement par réception fournisseur, pour que les lots soient tracés", ""],
        ["Tontine", "1 session annuelle, 1 session supplémentaire, 2 packs (mise 100 et mise 200)", ""],
        ["Paramètres à relever", "Mise minimale pack, distribution sur commande seule, validation automatique des commandes, fin de session", ""],
    ]
    sheet(wb, "Jeu de données", ["Donnée", "Contenu minimal", "Valeur utilisée"], [24, 100, 40], dataset)

    sheet(wb, "Campagne", HEAD, WIDTHS, rows, status_col="O")

    trace = [[key, path, title, ", ".join(covered[key])] for key, (path, title) in tests.items()]
    sheet(wb, "Traçabilité e2e", ["Réf.", "Fichier", "Scénario automatisé", "Cas du cahier"], [9, 60, 90, 26], trace)

    annex = 0
    if len(sys.argv) > 1:
        source = openpyxl.load_workbook(sys.argv[1], read_only=True)
        extra = []
        for ws_ in source:
            header = None
            for values in ws_.iter_rows(values_only=True):
                if values and values[0] == "ID":
                    header = list(values)
                elif header and values and values[0]:
                    item = dict(zip(header, values))
                    extra.append([ws_.title] + [item.get(k) or "" for k in
                                                ("ID", "Titre", "Canal", "Rôle", "Préconditions", "Étapes",
                                                 "Résultat attendu", "Priorité")] + ["", "", ""])
        annex = len(extra)
        sheet(wb, "Annexe cas par lot",
              ["Lot", "ID", "Titre", "Canal", "Rôle", "Préconditions", "Étapes", "Résultat attendu", "Priorité",
               "Résultat", "Date", "Commentaire"],
              [8, 12, 40, 13, 16, 30, 50, 55, 9, 12, 11, 30], extra, status_col="J")
    wb.save(OUT)
    kinds = Counter(r[4] for r in rows)
    new = sum(1 for r in rows if r[13] == "Nouveau")
    print(f"{len(PARCOURS)} parcours, {len(journey)} étapes, {len(seen)} écrans couverts")
    print(f"{len(rows)} cas ({dict(kinds)}), {new} nouveaux, {len(tests)} scénarios e2e, annexe {annex}")


if __name__ == "__main__":
    main()
