"""Copia somente os recursos públicos do painel e o cálculo compilado."""
from pathlib import Path
from shutil import copyfile
from zipfile import ZipFile
import io
import re

site=Path("target/site")
publico=Path("../src/main/resources/static")
for arquivo in ["manrope.woff2","painel.css","painel.js","marca.svg"]:
    copyfile(publico/arquivo,site/arquivo)
html=(publico/"index.html").read_text()
recurso=re.search(r'/webjars/echarts/([\d.]+)/dist/echarts.min.js',html)
versao=recurso.group(1)
with ZipFile("../target/meta.jar") as jar:
    with ZipFile(io.BytesIO(jar.read(f"BOOT-INF/lib/echarts-{versao}.jar"))) as biblioteca:
        (site/"echarts.js").write_bytes(biblioteca.read("META-INF/resources"+recurso.group(0)))
        for nome in biblioteca.namelist():
            if nome.split("/")[-1] in ("LICENSE","NOTICE"):
                (site/(nome.split("/")[-1]+".txt")).write_bytes(biblioteca.read(nome))
copyfile("../docs/licenca-manrope.txt",site/"licenca-manrope.txt")
html=html.replace(recurso.group(0),"/echarts.js").replace('href="/','href="./').replace('src="/','src="./')
html=html.replace('<script defer src="./painel.js">','<script defer src="./calculo.js"></script>\n<script defer src="./local.js"></script>\n<script defer src="./painel.js">')
html=html.replace('<h3>Análise inteligente</h3>', '<h3>Demonstração pública</h3>').replace(
    html.split('<h3>Análise inteligente</h3>')[1].split('<h3>Sobre o projeto')[0],
    '<p>Esta página usa a mesma classe Java de cálculo do servidor, compilada para o navegador com TeaVM. Todos os valores ficam nesta aba. O chat com IA está disponível apenas na instalação com o serviço de inferência conectado.</p>')
html=html.replace('<meta charset="utf-8">',"""<meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'none'; object-src 'none'; base-uri 'none'; form-action 'none'">""")
(site/"index.html").write_text(html)
copyfile("local.js",site/"local.js")
