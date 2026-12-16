#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
mvn -B -ntp verify
python3 -B -m unittest discover -s testes -p 'teste*.py'
python3 -B testes/auditoria.py
if [[ -s .execucao/porta ]]; then
  export PORTA=$(cat .execucao/porta)
  python3 -B testes/validar.py "$@"
elif [[ $# -gt 0 ]]; then
  echo "Inicie o serviço para validar a inferência."
  exit 1
fi
