#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
rm -rf -- target/java target/site
mkdir -p target/java/br/dev/meta target/site
cp ../src/main/java/br/dev/meta/Calculadora.java Navegador.java target/java/br/dev/meta/
mvn -B -ntp process-classes
python3 -B montar.py
python3 -B ../testes/publicacao.py target/site
