"""Verifica a fronteira de distribuicao da demonstracao estatica."""
from pathlib import Path
import re
import sys

raiz = Path(sys.argv[1] if len(sys.argv) > 1 else "demonstracao/target/site")
obrigatorios = {"index.html", "painel.css", "painel.js", "marca.svg", "manrope.woff2",
                "echarts.js", "calculo.js", "local.js", "licenca-manrope.txt"}
permitidos = obrigatorios | {"LICENSE.txt", "NOTICE.txt"}
if not raiz.is_dir() or raiz.is_symlink():
    sys.exit("Diretorio de publicacao invalido.")
itens = list(raiz.rglob("*"))
nomes = {p.relative_to(raiz).as_posix() for p in itens}
if not obrigatorios <= nomes or not nomes <= permitidos or any(p.is_symlink() or not p.is_file() for p in itens):
    sys.exit("Artefato fora da lista de publicacao ou arquivo obrigatorio ausente.")
html = (raiz / "index.html").read_text()
for regra in ("default-src 'none'", "script-src 'self'", "connect-src 'none'", "form-action 'none'"):
    if regra not in html:
        sys.exit("Politica de seguranca da demonstracao incompleta.")
if re.search(r'<script[^>]+src=["\x27](?:https?:|//)', html, re.I):
    sys.exit("Script externo na demonstracao.")
print("Artefato estatico validado: somente arquivos autorizados.")
