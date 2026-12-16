#!/usr/bin/env bash
set -Eeuo pipefail
cd -- "$(dirname -- "$0")"
umask 077
if [[ ${TUNEL:-nao} == sim && ${IA:-nao} == sim ]]; then
  echo "A inferencia e privada. Nao e permitido iniciar IA em modo tunel." >&2
  exit 1
fi
mkdir -p .execucao
chmod 700 .execucao
if [[ -s .execucao/java.pid ]]; then
  read -r pid inicio < .execucao/java.pid
  if [[ -e /proc/$pid/stat && $(awk '{print $22}' "/proc/$pid/stat") == "$inicio" ]]; then
    echo "Já está em execução. Use ./parar.sh antes de reiniciar."
    exit 1
  fi
fi
if [[ ${1:-} != --pronto ]]; then mvn -q -B -ntp package -DskipTests; fi
test -f target/meta.jar
export ENDERECO=127.0.0.1 IA=${IA:-nao} MODO=${MODO:-hibrido} SERVICO=${SERVICO:-llama}
export PORTAPONTE=${PORTAPONTE:-18096}
if [[ "$SERVICO" == ollama ]]; then export PORTAMODELO=${PORTAMODELO:-11434}
else export PORTAMODELO=${PORTAMODELO:-18097}; fi
selecionar_porta() {
  python3 - "$@" <<'PY'
import sys,socket
for p in map(int,sys.argv[1:]):
    if not 1024<=p<=65535:
        sys.exit("Porta inválida")
    with socket.socket() as s:
        s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
        try:s.bind(("127.0.0.1",p))
        except OSError:continue
        print(p)
        sys.exit(0)
sys.exit("Porta ocupada. Ajuste a configuração.")
PY
}
if [[ -z ${PORTA:-} ]]; then PORTA=$(selecionar_porta {8095..8115})
else PORTA=$(selecionar_porta "$PORTA"); fi
export PORTA
echo "$PORTA" > .execucao/porta
registrar_processo() {
  local nome=$1
  shift
  nohup "$@" > ".execucao/$nome.log" 2>&1 < /dev/null &
  local pid=$!
  printf '%s %s\n' "$pid" "$(awk '{print $22}' "/proc/$pid/stat")" > ".execucao/$nome.pid"
}
trap './parar.sh' ERR
if [[ "$IA" == sim ]]; then
  export CHAVE=${CHAVE:-$(python3 -c 'import secrets;print(secrets.token_hex(32))')}
  selecionar_porta "$PORTAPONTE" >/dev/null
  if [[ "$SERVICO" == llama && -n ${MODELO:-} && ( "$MODO" != experimental || ${PERMITIRHIBRIDO:-nao} == sim ) ]]; then
    if [[ -r $MODELO ]] && command -v "${LLAMA:-llama-server}" >/dev/null; then
      selecionar_porta "$PORTAMODELO" >/dev/null
      export CHAVEMODELO=$(python3 -c 'import secrets;print(secrets.token_hex(32))')
      export LLAMA_API_KEY="$CHAVEMODELO"
      registrar_processo modelo "${LLAMA:-llama-server}" --host 127.0.0.1 --port "$PORTAMODELO" \
        -m "$MODELO" -a "${NOMEMODELO:-$(basename "$MODELO" .gguf)}" -c 1536 -ngl 0 -t 2 -np 1 \
        --no-webui --no-slots --log-disable
      unset LLAMA_API_KEY
      for tentativa in {1..60}; do
        if curl --noproxy '*' --max-time 1 -fs "http://127.0.0.1:$PORTAMODELO/health" >/dev/null; then break; fi
        sleep 1
      done
    else echo "Modelo ou executável ausente. Iniciando calculadora sem inferência."; fi
  fi
  registrar_processo ponte python3 -IB ponte/servidor.py
fi
registrar_processo java java -XX:ActiveProcessorCount=2 -Xms32m -Xmx224m -jar target/meta.jar
for tentativa in {1..60}; do
  if curl --noproxy '*' --max-time 2 -fs "http://127.0.0.1:$PORTA/" >/dev/null; then
    echo "MetaCalculadora disponível em http://127.0.0.1:$PORTA"
    curl --noproxy '*' -fs --max-time 4 "http://127.0.0.1:$PORTA/api/estado" || true
    echo
    exit 0
  fi
  sleep 1
done
echo "O servidor não iniciou. Confira .execucao/java.log"
./parar.sh
exit 1
