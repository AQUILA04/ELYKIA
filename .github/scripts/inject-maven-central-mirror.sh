#!/usr/bin/env bash
# Ajoute le miroir Google de Maven Central au settings.xml généré par
# setup-java (serveur « github »), sans remplacer les identifiants.
# Sans fichier cible, ne fait rien : les builds utilisent alors
# .github/maven/ci-settings.xml.
set -euo pipefail

target="${1:-${GITHUB_WORKSPACE:-}/settings.xml}"
if [ ! -f "$target" ]; then
  echo "Pas de settings.xml de déploiement ($target) : miroir non fusionné."
  exit 0
fi
if grep -q 'google-maven-central' "$target"; then
  echo "Miroir Maven Central déjà présent dans $target"
  exit 0
fi
if ! grep -q '</settings>' "$target"; then
  echo "settings.xml sans balise </settings> : $target" >&2
  exit 1
fi

python3 - "$target" << 'PY'
import sys
from pathlib import Path

path = Path(sys.argv[1])
text = path.read_text()
block = """  <mirrors>
    <mirror>
      <id>google-maven-central</id>
      <name>GCS Maven Central mirror</name>
      <url>https://maven-central.storage-download.googleapis.com/maven2</url>
      <mirrorOf>central</mirrorOf>
    </mirror>
  </mirrors>
"""
path.write_text(text.replace("</settings>", block + "</settings>", 1))
print(f"Miroir Maven Central ajouté dans {path} (serveur GitHub Packages conservé).")
PY
