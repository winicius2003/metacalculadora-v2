"""Detecta caminhos privados e artefatos sensiveis nos commits alcancaveis."""
from pathlib import PurePosixPath
import subprocess
import sys

dados = subprocess.check_output(["git", "log", "--all", "--format=", "--name-only", "-z"])
privados = {"axioma", "mms", "arapuku", "laboratorio", "research", "privado", "modelos"}
extensoes = {".gguf", ".safetensors", ".npz", ".pt", ".pth", ".onnx", ".ckpt",
             ".pkl", ".pickle", ".db", ".sqlite", ".sqlite3", ".pem", ".key",
             ".p12", ".jks", ".bin", ".zip", ".tar", ".gz", ".har", ".parquet"}
falhas = set()
for item in dados.split(b"\0"):
    caminho = PurePosixPath(item.decode("utf-8", errors="replace").strip("\n"))
    if not caminho.name:
        continue
    if any(p.casefold() in privados for p in caminho.parts) or caminho.suffix.casefold() in extensoes or caminho.name.startswith(".env"):
        falhas.add(str(caminho))
if falhas:
    sys.exit(f"Historico contem {len(falhas)} caminho(s) proibido(s). Revise localmente; nao exponha os nomes nos logs.")
print("Historico acessivel: nenhum caminho proibido encontrado.")
