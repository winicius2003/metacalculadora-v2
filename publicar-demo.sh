#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"
umask 077
command -v cloudflared >/dev/null || { echo "Instale cloudflared antes da demonstração."; exit 1; }
if [[ -f .execucao/java.pid ]]; then echo "Encerre a execução local com ./parar.sh antes da demonstração."; exit 1; fi
./verificar.sh
export TUNEL=sim IA=sim
./iniciar.sh --pronto
trap './parar.sh' EXIT
trap 'exit 130' INT TERM
export PORTA=$(cat .execucao/porta)
for tentativa in {1..35}; do
  if curl --noproxy '*' --max-time 3 -fs "http://127.0.0.1:$PORTA/api/estado" | grep -q '"disponivel":true'; then break; fi
  sleep 2
done
python3 -B testes/validar.py --real
echo "O link público dará acesso à calculadora e à análise limitada. Mantenha o computador ligado e este terminal aberto."
read -r -p "Autoriza a exposição pública temporária? Digite PUBLICAR para continuar. " resposta
[[ $resposta == PUBLICAR ]] || { echo "Túnel cancelado."; exit 1; }
mkdir -p .execucao/cloudflare
env -i PATH="$PATH" HOME="$PWD/.execucao/cloudflare" HTTPS_PROXY="${HTTPS_PROXY:-}" \
  HTTP_PROXY="${HTTP_PROXY:-}" NO_PROXY="127.0.0.1,localhost,${NO_PROXY:-}" \
  SSL_CERT_FILE="${SSL_CERT_FILE:-}" cloudflared tunnel --no-autoupdate \
  --protocol http2 --metrics 127.0.0.1:0 --url "http://127.0.0.1:$PORTA" >.execucao/tunel.log 2>&1 &
pid=$!
printf '%s %s\n' "$pid" "$(awk '{print $22}' "/proc/$pid/stat")" > .execucao/tunel.pid
for tentativa in {1..40}; do
  kill -0 "$pid" 2>/dev/null || break
  url=$(grep -Eo 'https://[a-z0-9-]+\.trycloudflare\.com' .execucao/tunel.log | head -1 || true)
  if [[ -n "$url" ]] && curl -fs --max-time 4 "$url/api/estado" | grep -q '"disponivel":true'; then
    python3 -B testes/validar.py --real --url "$url"
    printf 'Demonstração verificada em %s\nCtrl+C encerra o acesso.\n' "$url"
    wait "$pid"
    exit 0
  fi
  sleep 2
done
echo "Não foi possível confirmar uma URL externa. Consulte .execucao/tunel.log."
exit 1
