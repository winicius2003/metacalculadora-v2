"""Confronta todas as propriedades do painel entre JVM e código compilado."""
import json
import os
import random
import subprocess
import urllib.request

random.seed(44)
exemplos=[]


def ajuste():
    return dict(indice=random.randint(-1,2),percentual=random.randint(-100,200))


for i in range(100):
    periodo=random.randint(1,31)
    a=random.randint(1,97)
    b=random.randint(1,99-a)
    itens=[dict(atual=random.randint(0,100000)/100,meta=random.randint(1,100000)/100,peso=p)
           for p in [a,b,100-a-b]]
    exemplos.append(dict(periodo=periodo,dias=random.randint(1,periodo),fixo=random.randint(0,999999)/100,
        bonus=random.randint(0,999999)/100,teto=random.randint(100,300),indicadores=itens,
        primeiro=ajuste(),segundo=ajuste()))

script="""
const fs=require('fs');
const {calcularMeta}=require('./demonstracao/target/site/calculo.js');
"""+open("demonstracao/local.js").read()+"""
console.log(JSON.stringify(JSON.parse(fs.readFileSync(0)).map(painelLocal)));
"""
locais=json.loads(subprocess.check_output(["node","-e",script],input=json.dumps(exemplos).encode()))
http=urllib.request.build_opener(urllib.request.ProxyHandler({}))
url="http://127.0.0.1:"+os.getenv("PORTA","8095")+"/api/calculo"
for i,exemplo in enumerate(exemplos):
    req=urllib.request.Request(url,json.dumps(exemplo).encode(),{"Content-Type":"application/json"})
    with http.open(req,timeout=5) as resposta:
        real=json.load(resposta)
    assert real==locais[i],f"Divergência no conjunto {i}"
print("100 comparações completas entre o servidor e a versão web passaram.")
