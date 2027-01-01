#!/usr/bin/env python3
"""
Garde-fou Flyway : empêche deux scripts différents de porter le même numéro de version
entre la branche courante et `main` (la base de production applique les scripts de `main`).

Règles vérifiées sur la branche courante (HEAD), comparée à la référence `main`
(par défaut `origin/main`, surchargeable par la variable d'environnement FLYWAY_MAIN_REF) :

  1. Pas deux scripts locaux avec le même numéro de version.
  2. Chaque script de `main` existe localement avec le même nom et le même contenu
     (même somme de contrôle Flyway) : un script livré en production ne se modifie jamais,
     il se reporte tel quel.
  3. Un script local dont le numéro est déjà pris sur `main`, ou situé dans la plage
     réservée à `main` (V052–V061, correctifs de production d'ici la mise en production
     de la migration), doit être identique au script de `main`.

Sur `main` elle-même (HEAD == référence), seule la règle 1 s'applique.
Sortie : code 0 si tout est conforme, 1 sinon (avec la liste des écarts).
"""

import os
import re
import subprocess
import sys

MIGRATION_DIR = "backend/src/main/resources/db/migration"
RESERVED_MAIN_RANGE = range(52, 62)  # V052..V061 inclus
# Accepte les sous-versions Flyway (V063_1, V063.1) : sans cela ces scripts échapperaient au contrôle.
VERSION_RE = re.compile(r"^V(\d+(?:[._]\d+)*)__(.+)\.sql$")


def git(*args):
    return subprocess.run(["git", *args], check=True, capture_output=True, text=True).stdout


def ref_exists(ref):
    return subprocess.run(["git", "rev-parse", "--verify", "--quiet", ref],
                          capture_output=True).returncode == 0


def list_scripts(ref):
    """Retourne {nom_fichier: blob_sha} pour les scripts Flyway de la révision."""
    out = git("ls-tree", ref, f"{MIGRATION_DIR}/")
    scripts = {}
    for line in out.splitlines():
        meta, path = line.split("\t", 1)
        name = os.path.basename(path)
        if VERSION_RE.match(name):
            scripts[name] = meta.split()[2]
    return scripts


def version_of(name):
    return tuple(int(part) for part in re.split(r"[._]", VERSION_RE.match(name).group(1)))


def label(version):
    return "V" + "_".join([f"{version[0]:03d}", *map(str, version[1:])])


def main():
    main_ref = os.environ.get("FLYWAY_MAIN_REF", "origin/main")
    errors = []

    local = list_scripts("HEAD")
    by_version = {}
    for name in local:
        by_version.setdefault(version_of(name), []).append(name)
    for version, names in sorted(by_version.items()):
        if len(names) > 1:
            errors.append(f"{label(version)} utilisé par plusieurs scripts : {', '.join(sorted(names))}")

    if not ref_exists(main_ref):
        print(f"::error::Référence {main_ref} introuvable (git fetch origin main).")
        return 1

    if git("rev-parse", "HEAD").strip() != git("rev-parse", main_ref).strip():
        remote = list_scripts(main_ref)
        remote_versions = {version_of(n): n for n in remote}

        for name, blob in sorted(remote.items()):
            if name not in local:
                errors.append(f"{name} (main, en production) absent ou renommé sur la branche : à reporter tel quel")
            elif local[name] != blob:
                errors.append(f"{name} diffère de main : un script livré en production ne doit jamais changer")

        for name in sorted(local):
            version = version_of(name)
            if name in remote:
                continue
            if version in remote_versions:
                errors.append(f"{name} : {label(version)} est déjà pris sur main par {remote_versions[version]}")
            elif version[0] in RESERVED_MAIN_RANGE:
                errors.append(f"{name} : {label(version)} est dans la plage réservée à main "
                              f"(V{RESERVED_MAIN_RANGE.start:03d}–V{RESERVED_MAIN_RANGE.stop - 1:03d})")

    if errors:
        for err in errors:
            print(f"::error::Flyway : {err}")
        return 1
    print(f"Flyway : {len(local)} scripts conformes à {main_ref} "
          f"(plage réservée à main : V{RESERVED_MAIN_RANGE.start:03d}–V{RESERVED_MAIN_RANGE.stop - 1:03d}).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
