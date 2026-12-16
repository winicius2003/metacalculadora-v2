#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
for nome in tunel java ponte modelo; do
  arquivo=".execucao/$nome.pid"
  [[ -f $arquivo ]] || continue
  read -r pid inicio < "$arquivo" || continue
  if [[ $pid =~ ^[0-9]+$ && -n "$inicio" && -r /proc/$pid/stat && $(awk '{print $22}' "/proc/$pid/stat") == "$inicio" ]]; then
    kill -TERM "$pid" 2>/dev/null || true
    for n in {1..50}; do
      if [[ ! -e /proc/$pid/stat ]] || [[ $(awk '{print $3}' "/proc/$pid/stat" 2>/dev/null || true) == Z ]]; then break; fi
      sleep .1
    done
  fi
  rm -f -- "$arquivo"
done
rm -f .execucao/porta
echo "Serviços da MetaCalculadora encerrados."
