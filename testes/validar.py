"""Provas de integração locais e verificação do endereço temporário."""
import argparse
import concurrent.futures
import json
import os
from pathlib import Path
import statistics
import time
import urllib.request
import urllib.error
import uuid

parser=argparse.ArgumentParser()
parser.add_argument("--url",default="http://127.0.0.1:"+os.getenv("PORTA","8095"))
parser.add_argument("--real",action="store_true")
parser.add_argument("--completo",action="store_true")
args=parser.parse_args()
exemplo=json.loads(Path("testes/exemplo.json").read_text())
base=args.url.rstrip("/")
http=urllib.request.build_opener(urllib.request.ProxyHandler({})) if base.startswith("http://127.0.0.1:") else urllib.request.build_opener()


def chamar(rota, dados=None, esperado=200):
    req=urllib.request.Request(base+rota,json.dumps(dados).encode() if dados is not None else None,
                               {"Content-Type":"application/json","Accept":"*/*"})
    try:
        res=http.open(req,timeout=29)
    except urllib.error.HTTPError as e:
        res=e
    with res:
        assert res.geturl()==base+rota and res.status==esperado,(rota,res.status,esperado)
        if esperado!=200:
            return
        if rota=="/":
            assert "frame-ancestors 'none'" in res.headers.get("Content-Security-Policy","")
            assert "MetaCalculadora 2.0" in res.read().decode()
            return
        return json.load(res)


def pedido(q):
    return dict(id=str(uuid.uuid4()),pergunta=q,entrada=exemplo)


def amostra():
    pasta=Path(".execucao")
    ids={f.stem:f.read_text().split()[0] for f in pasta.glob("*.pid") if f.stem in ["java","ponte","modelo"]}
    total={}
    for nome,pid in ids.items():
        raiz=Path("/proc")/pid
        if not raiz.exists():
            continue
        stat=(raiz/"stat").read_text().split()
        total[nome]=((int(stat[13])+int(stat[14]))/os.sysconf("SC_CLK_TCK"),int(stat[23])*os.sysconf("SC_PAGE_SIZE")/1048576)
    return total


def medir():
    perguntas=[("Quanto falta para atingir minha meta?","8,35"),("Qual indicador apresenta maior oportunidade de melhoria?","Indicador B"),
               ("O que acontece se meu desempenho aumentar 10%?","5.216,30"),("Como posso melhorar meu resultado projetado?","130,93"),
               ("Qual cenário apresenta a melhor estimativa?","78,30")]
    inicio=time.monotonic()
    cpu=amostra()
    pico={}
    tempos=[]
    ferramentas=set()
    with concurrent.futures.ThreadPoolExecutor(1) as pool:
        for q,esperado in perguntas:
            tarefa=pool.submit(chamar,"/api/analise",pedido(q))
            while not tarefa.done():
                for nome,(_,rss) in amostra().items():
                    pico[nome]=max(pico.get(nome,0),rss)
                time.sleep(.05)
            r=tarefa.result()
            assert esperado in r["resumo"] and r["acao"] and r["sugestao"]
            ferramentas.update(r["ferramentas"])
            tempos.append(r["tempoMs"])
            print(r["modo"],r["rota"],r["acao"],r["tempoMs"],"ms")
    assert len(ferramentas)==6
    fim=amostra()
    duracao=time.monotonic()-inicio
    print("Mediana em ms",statistics.median(tempos),"Mínimo",min(tempos),"Máximo",max(tempos))
    for nome,(tempo,_) in cpu.items():
        print(nome,"RSS máximo (MiB)",round(pico[nome],1),"CPU média (% de um núcleo)",round(100*(fim[nome][0]-tempo)/duracao,1))


if __name__=="__main__":
    chamar("/")
    for rota in ["/.env","/actuator","/v1/models","/ponte/servidor.py","/api/interno"]:
        chamar(rota,esperado=404)
    assert chamar("/api/calculo",exemplo)["atual"]["remuneracao"]==5033
    chamar("/api/calculo",{**exemplo,"dias":0},400)
    estado=chamar("/api/estado")
    print("Calculadora e perímetro HTTP verificados.",estado)
    if args.real or args.completo:
        assert estado["disponivel"],"Sem inferência real. Publicação interrompida."
        if args.completo:
            medir()
        else:
            r=chamar("/api/analise",pedido("O que acontece se o desempenho aumentar 10%?"))
            assert "5.216,30" in r["resumo"] and len(r["ferramentas"])==6 and r["sugestao"]
            assert r["modo"] in ("hibrido","experimental") and r["motor"].startswith("Motor local")
            print("Análise confirmada por",r["motor"],r["tempoMs"],"ms")
