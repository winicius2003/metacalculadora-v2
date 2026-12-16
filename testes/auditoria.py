"""Checagens locais do conteúdo distribuível. Revisão complementar à dos endpoints."""
import pathlib
import re
import subprocess
import sys
import zipfile

raiz=pathlib.Path(".")
falhas=[]
secretos=re.compile(rb"-----BEGIN (?:RSA |EC |OPENSSH )?PRIVATE KEY-----|gh[pousr]_[A-Za-z0-9]{30,}|github_pat_[A-Za-z0-9_]{35,}|AKIA[A-Z0-9]{16}|sk-[A-Za-z0-9-]{28,}|Bearer [A-Za-z0-9._-]{25,}")
proibidos={".gguf",".db",".npz",".log",".pt",".key",".pem",".zip",".tar",".safetensors",".onnx",".pyc",".class",".jar"}
contagem=0
for f in raiz.rglob("*"):
    if any(p in {".git",".execucao","target","__pycache__"} for p in f.parts) or f.is_dir():continue
    contagem+=1
    if f.is_symlink() or f.suffix in proibidos or "_" in f.name or f.name.startswith(".env"):
        falhas.append(str(f))
    if secretos.search(f.read_bytes()) or any(p.lower() in {"privado","research","laboratorio","modelos","nucleo"} for p in f.parts):
        falhas.append(str(f))
    if f.suffix==".sh":subprocess.run(["bash","-n",str(f)],check=True)
    if f.suffix==".py":compile(f.read_text(),str(f),"exec")
    if f.suffix==".js" and re.search(r"innerHTML|eval\(|new Function|document\.write",f.read_text()):falhas.append(str(f))
jar=raiz/"target/meta.jar"
if jar.exists():
    with zipfile.ZipFile(jar) as z:
        for nome in z.namelist():
            if nome.startswith("BOOT-INF/classes/") and pathlib.Path(nome).suffix in proibidos-{".class"}:
                falhas.append(nome)
if falhas:sys.exit("Revise os arquivos "+str(falhas))
print("Inspeção estática concluída em",contagem,"arquivos. Nenhuma ocorrência nas regras locais.")
