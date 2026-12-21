# Documentation Utilisateur

Ce dossier contient les sources du guide utilisateur généré avec [MkDocs](https://www.mkdocs.org/).

## Pré-requis

*   Python installé.
*   MkDocs et le thème Material installés.

## Installation

Ouvrez un terminal dans ce dossier et exécutez :

```bash
pip install mkdocs mkdocs-material
```

## Commandes

### Prévisualisation en direct
Pour voir le site en local avec rechargement automatique :

```bash
python apply_company_name.py
mkdocs serve -f .generated/mkdocs.yml
```
Le site sera accessible sur `http://127.0.0.1:8000`. Le nom d’entreprise vient du pack `deploy/companies/<slug>/company.json` (`COMPANY_SLUG`, défaut `amenouveve-yaveh`).

### Génération du site statique (Build)
Pour générer les fichiers HTML servis par l’admin :

```bash
python apply_company_name.py
python generate_rag_index.py
python -m mkdocs build -f .generated/mkdocs.yml -d ../frontend/src/user-guide
```
