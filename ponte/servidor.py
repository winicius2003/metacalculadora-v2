"""Adaptador privado. Não importa o desktop nem persiste o contexto do visitante."""
import hmac
import importlib
import http.client
import json
import os
import re
import socket
import sys
import threading
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MODO = os.getenv("MODO", "hibrido")
SERVICO = os.getenv("SERVICO", "llama")
PORTA = int(os.getenv("PORTAMODELO", "11434" if SERVICO == "ollama" else "18097"))
CHAVE = os.environ["CHAVE"]
if len(CHAVE) < 32 or MODO not in ("hibrido", "alternativo", "experimental") or SERVICO not in ("llama", "ollama"):
    raise SystemExit("Configuração inválida.")
if os.getenv("NUCLEO") and MODO != "alternativo":
    sys.path.insert(0, os.environ["NUCLEO"])
    pacote = os.environ.get("NUCLEO_PACOTE", "")
    if not re.fullmatch(r"[A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z_][A-Za-z0-9_]*)*", pacote):
        raise SystemExit("Configure NUCLEO_PACOTE apenas no ambiente privado.")
    Core = importlib.import_module(pacote + ".core").Core
    Cancelled = importlib.import_module(pacote + ".model").Cancelled
else:
    Core = None
    Cancelled = InterruptedError

ACOES = {"ritmo", "foco", "simular", "comparar", "preservar", "iniciar", "revisar", "teto"}
GEN = threading.Lock()
ATIVOS = {}
TRAVA = threading.Lock()
pronto = threading.Event()


def objeto(pares):
    if len(pares) != len(dict(pares)):
        raise ValueError()
    return dict(pares)


def ler(texto):
    return json.loads(texto, object_pairs_hook=objeto)


def validar(texto, opcoes):
    dado = ler(texto)
    if not isinstance(dado, dict) or set(dado) != {"acao"} or dado["acao"] not in opcoes:
        raise ValueError()
    return dado["acao"]


def consultar(caminho, corpo=None, cancel=None):
    conn = http.client.HTTPConnection("127.0.0.1", PORTA, timeout=20 if corpo else 1.5)
    final = threading.Event()

    def interromper():
        while not final.wait(.08):
            if cancel.is_set() and conn.sock:
                try:
                    conn.sock.shutdown(socket.SHUT_RDWR)
                except OSError:
                    pass
                return
    try:
        headers = {"Content-Type": "application/json"}
        if os.getenv("CHAVEMODELO"):
            headers["Authorization"] = "Bearer " + os.environ["CHAVEMODELO"]
        if cancel:
            threading.Thread(target=interromper, daemon=True).start()
        conn.request("POST" if corpo else "GET", caminho,
                     json.dumps(corpo, ensure_ascii=False).encode() if corpo else None, headers)
        resposta = conn.getresponse()
        if resposta.status != 200:
            raise ConnectionError()
        return ler(resposta.read(65536))
    finally:
        final.set()
        conn.close()


class Contexto:
    def __init__(self, fatos):
        self.fatos = fatos

    def recall(self, pergunta):
        return [{"kind": "indicadores", "id": "atual", "text": self.fatos}]

    def history(self, sessao):
        return []

    def add_turn(self, *args):
        # O dashboard fornece o estado completo a cada chamada.
        pass


class Local:
    def __init__(self, opcoes):
        self.opcoes = opcoes
        if SERVICO == "ollama":
            self.name = os.getenv("NOMEMODELO", "qwen2.5:0.5b")
            if self.name not in [m["name"] for m in consultar("/api/tags")["models"]]:
                raise ConnectionError()
        else:
            self.name = consultar("/v1/models")["data"][0]["id"]
        if not re.fullmatch(r"[a-zA-Z0-9.:-][a-zA-Z0-9._:-]{0,63}", self.name):
            raise ValueError()

    def chat(self, messages, cancel, emit=None, limit=64, temperature=0):
        if cancel.is_set():
            raise Cancelled()
        schema = {"type": "object", "properties": {"acao": {"type": "string", "enum": self.opcoes}},
                  "required": ["acao"], "additionalProperties": False}
        instrucao = ("Escolha a melhor ação permitida para o objetivo e os indicadores fornecidos. "
                     "Retorne só um objeto JSON com a chave acao. Opções: " + ", ".join(self.opcoes))
        mensagens = [dict(m) for m in messages]
        mensagens[0]["content"] += " " + instrucao
        if SERVICO == "ollama":
            saida = consultar("/api/chat", {"model": self.name, "messages": mensagens, "stream": False,
                "format": schema, "keep_alive": "3m", "options": {"num_ctx": 1536, "num_predict": 32,
                "temperature": 0, "num_gpu": 0, "num_thread": 2}}, cancel)
            texto = saida["message"]["content"]
        else:
            saida = consultar("/v1/chat/completions", {"model": self.name, "messages": mensagens,
                "max_tokens": 32, "temperature": 0, "stream": False,
                "response_format": {"type": "json_schema", "json_schema": {"name": "escolha",
                    "strict": True, "schema": schema}}}, cancel)
            texto = saida["choices"][0]["message"]["content"]
        validar(texto, self.opcoes)
        if emit:
            emit(texto)
        return texto


class Experimental:
    name = "Motor local experimental"

    def __init__(self, opcoes):
        self.opcoes = opcoes
        sys.path.insert(0, os.environ["LABORATORIO"])
        from experiment import Student
        self.motor = Student()
        for caso, esperada in [("Zero unidades, comece", "iniciar"), ("Teto esgotado", "teto"),
                               ("Mês encerrado, revise o resultado", "revisar")]:
            if self.escolher(caso, ["iniciar", "teto", "revisar"]) != esperada:
                raise ValueError()

    def escolher(self, texto, opcoes):
        saida = self.motor.generate(texto + ' JSON {"acao":"..."} Opções ' + ','.join(opcoes), 32)
        return validar(saida["text"], opcoes)

    def chat(self, messages, cancel, emit=None, limit=32, temperature=0):
        if cancel.is_set():
            raise Cancelled()
        return json.dumps({"acao": self.escolher(messages[-1]["content"], self.opcoes)})


def inferir(dados, cancel, modo):
    opcoes = dados["opcoes"]
    if not isinstance(opcoes, list) or not 1 <= len(opcoes) <= 8 or not set(opcoes) <= ACOES:
        raise ValueError()
    objetivo, fatos = dados["objetivo"], dados["fatos"]
    if not isinstance(objetivo, str) or not isinstance(fatos, str) or len(objetivo) > 160 or len(fatos) > 680:
        raise ValueError()
    modelo = Experimental(opcoes) if modo == "experimental" else Local(opcoes)
    nome = ("Ollama" if SERVICO == "ollama" else "llama.cpp") + " · " + modelo.name
    if modo == "alternativo":
        texto = modelo.chat([{"role": "system", "content": "Analise metas comerciais."},
                             {"role": "user", "content": objetivo + "\n" + fatos}], cancel)
        rota = "direta"
    else:
        if Core is None:
            raise RuntimeError()
        resultado = Core(Contexto(fatos), fast=modelo, deep=modelo).generate(
            objetivo, session=str(uuid.uuid4()), cancel=cancel)
        if resultado.status != "completed" or resultado.model_calls != 1:
            raise RuntimeError()
        texto, rota = resultado.answer, resultado.route
        nome = "Motor local + " + nome if modo == "hibrido" else modelo.name
    if cancel.is_set():
        raise Cancelled()
    return dict(motor=nome, modo=modo, rota=rota, acao=validar(texto, opcoes))


def decidir(dados, cancel):
    try:
        return inferir(dados, cancel, MODO)
    except Exception:
        if MODO != "experimental" or os.getenv("PERMITIRHIBRIDO") != "sim" or cancel.is_set():
            raise
        return inferir(dados, cancel, "hibrido")


class HTTP(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def responder(self, status, resposta):
        corpo = json.dumps(resposta, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(corpo)))
        self.end_headers()
        self.wfile.write(corpo)

    def do_POST(self):
        if not hmac.compare_digest(self.headers.get("Authorization", ""), "Bearer " + CHAVE):
            return self.responder(403, {})
        try:
            tamanho = int(self.headers["Content-Length"])
            if tamanho > 4096 or tamanho < 2:
                raise ValueError()
            dados = ler(self.rfile.read(tamanho))
            if self.path == "/estado":
                if not pronto.is_set() or (MODO != "alternativo" and Core is None):
                    return self.responder(503, {})
                if ultimo["modo"] != "experimental":
                    Local(["ritmo"])
                return self.responder(200, ultimo)
            chave = str(uuid.UUID(dados["id"]))
            if self.path == "/cancelar":
                with TRAVA:
                    if chave in ATIVOS:
                        ATIVOS[chave].set()
                return self.responder(200, {})
            if self.path != "/analisar" or not GEN.acquire(False):
                return self.responder(429, {})
            cancel = threading.Event()
            with TRAVA:
                ATIVOS[chave] = cancel
            try:
                r = decidir(dados, cancel)
                registrar(r)
                self.responder(200, r)
            finally:
                with TRAVA:
                    ATIVOS.pop(chave, None)
                GEN.release()
        except (BrokenPipeError, ConnectionResetError):
            return
        except Exception:
            if self.path == "/analisar":
                pronto.clear()
            self.responder(503, {})


def registrar(r):
    global ultimo
    ultimo = {k: r[k] for k in ("motor", "modo")}
    pronto.set()


def aquecer():
    while True:
        if not pronto.is_set() and GEN.acquire(False):
            try:
                registrar(decidir(dict(opcoes=["ritmo", "foco"], objetivo="Analise o ritmo para o fechamento",
                    fatos="Atual 75%. Projeção 92%. Prioridade A."), threading.Event()))
            except Exception:
                pass
            finally:
                GEN.release()
        threading.Event().wait(15)


if __name__ == "__main__":
    threading.Thread(target=aquecer, daemon=True).start()
    servidor = ThreadingHTTPServer(("127.0.0.1", int(os.getenv("PORTAPONTE", "18096"))), HTTP)
    servidor.handle_error = lambda *args: None
    servidor.serve_forever()
