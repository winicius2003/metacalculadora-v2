'use strict';
const $ = id => document.getElementById(id);
const todos = s => [...document.querySelectorAll(s)];
const fmt = n => n.toLocaleString('pt-BR', {maximumFractionDigits: 2});
const dinheiro = n => n.toLocaleString('pt-BR', {style:'currency',currency:'BRL'});
const pct = n => fmt(n) + '%';
const movimento = !matchMedia('(prefers-reduced-motion: reduce)').matches;
const desenhos = {
  grade:'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
  ajustes:'M3 6h4m4 0h10M3 12h10m4 0h4M3 18h6m4 0h8 M7 6a2 2 0 1 0 4 0 2 2 0 1 0-4 0M13 12a2 2 0 1 0 4 0 2 2 0 1 0-4 0M9 18a2 2 0 1 0 4 0 2 2 0 1 0-4 0',
  duvida:'M2 12a10 10 0 1 0 20 0 10 10 0 1 0-20 0M9 9a3 3 0 1 1 4.5 2.6Q12 12.5 12 14M12 17h.01',
  voltar:'M3 4v6h6M3 10a9 9 0 1 1 1 7',
  calculadora:'M6 2h12q2 0 2 2v16q0 2-2 2H6q-2 0-2-2V4q0-2 2-2M8 6h8v3H8z M8 13h.1m3.9 0h.1m3.9 0h.1M8 17h.1m3.9 0h.1m3.9 0h.1',
  apagar:'M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7m4-7v7',
  calendario:'M5 4h14q2 0 2 2v13q0 2-2 2H5q-2 0-2-2V6q0-2 2-2M7 2v5m10-5v5M3 10h18',
  baixo:'M6 9l6 6 6-6', seta:'M4 12h16m-6-6 6 6-6 6',
  alvo:'M21 12a9 9 0 1 1-9-9m5 9a5 5 0 1 1-5-5m0 5 6-6m-2 2V5l4-4v4h3l-4 4z',
  tendencia:'M2 17l7-7 4 4 8-9m-6 0h6v6',
  carteira:'M20 8V5q0-2-2-2L5 5Q3 5 3 8v10q0 2 2 2h15V8H3m18 4h-5a2 2 0 0 0 0 4h5z',
  moedas:'M3 6a8 3 0 1 0 16 0 8 3 0 1 0-16 0M3 6v11c0 4 16 4 16 0V6M3 11c0 4 16 4 16 0',
  grafico:'M3 20v-7h3v7zM10 20V8h3v12zM17 20V3h3v17z',
  lampada:'M9 17c0-4-4-4-4-9a7 7 0 0 1 14 0c0 5-4 5-4 9zM9 20h6M11 23h2',
  enviar:'M3 3l18 9-18 9 3-9zM6 12h9', parar:'M6 6h12v12H6z',
  pulso:'M2 12h5l3-8 4 16 3-8h5', escudo:'M12 2l8 3v6q0 7-8 11-8-4-8-11V5zM8 12l3 3 5-6',
  fechar:'M5 5l14 14M19 5 5 19'
};
function icone(el, nome) {
  const ns='http://www.w3.org/2000/svg';
  const svg=document.createElementNS(ns,'svg'), path=document.createElementNS(ns,'path');
  svg.setAttribute('viewBox','0 0 24 24');
  svg.setAttribute('aria-hidden','true');
  path.setAttribute('d',desenhos[nome]);
  svg.append(path);
  el.replaceChildren(svg);
}
todos('[data-icone]').forEach(el=>icone(el,el.dataset.icone));
function criar(tag,pai,texto='',classe='') {
  const el=document.createElement(tag);
  el.textContent=texto;
  if(classe) el.className=classe;
  pai.append(el);
  return el;
}
const nomes=['A','B','C'];
const campos=['atual','meta','peso'];
const gerais=['dias','periodo','fixo','bonus','teto'];
const padrao={dias:21,periodo:30,fixo:3200,bonus:2000,teto:150,linhas:[[960,1000,40],[600,800,35],[540,500,25]]};
nomes.forEach((nome,i)=>{
  criar('b',$('indicadores'),nome);
  campos.forEach(k=>{
    const el=criar('input',$('indicadores'));
    Object.assign(el,{id:k+i,type:'number',required:true,step:'0.01',min:k==='atual'?0:0.01,max:k==='peso'?100:99999999.99});
    el.setAttribute('aria-label',k+' do indicador '+nome);
  });
});
const cenarios=['primeiro','segundo'];
cenarios.forEach((id,i)=>{
  const caixa=criar('section',$('variacoes'));
  criar('h3',caixa,'Cenário '+(i+1));
  const select=criar('select',caixa);
  select.id=id;
  select.setAttribute('aria-label','Indicadores do cenário '+(i+1));
  ['Todos os indicadores',...nomes.map(n=>'Indicador '+n)].forEach((s,k)=>select.add(new Option(s,k-1)));
  const label=criar('label',caixa,'Variação');
  criar('b',label).id=id+'Valor';
  Object.assign(criar('input',label),{type:'range',min:-100,max:200,step:1,id:id+'Faixa'});
  criar('output',caixa).id=id+'Total';
  criar('small',caixa).id=id+'Indice';
});
let dados=null, painel=null, vista='percentual', grafico=null, revisao=0, atraso, temporizador, ativo, conectado=false;
function avisar(msg) {
  $('aviso').textContent=msg;
  clearTimeout(temporizador);
  temporizador=setTimeout(()=>$('aviso').textContent='',2800);
}
function pesos(){
  const valor=nomes.reduce((a,_,i)=>a+Number($('peso'+i).value),0);
  $('soma').textContent=pct(valor);
  $('soma').style.color=Math.abs(valor-100)<1e-7?'':'#ae351a';
  $('tetoTexto').textContent=$('teto').value+'%';
}
function ajustes(){
  return Object.fromEntries(cenarios.map(id=>{
    const percentual=Number($(id+'Faixa').value);
    $(id+'Valor').textContent=(percentual>0?'+':'')+pct(percentual);
    return [id,{percentual,indice:Number($(id).value)}];
  }));
}
function entrada(){
  return {...Object.fromEntries(gerais.map(k=>[k,Number($(k).value)])),
    indicadores:nomes.map((_,i)=>Object.fromEntries(campos.map(k=>[k,Number($(k+i).value)]))), ...ajustes()};
}
async function api(rota,d,signal){
  if(typeof painelLocal==='function'){
    if(rota==='estado')return {disponivel:false,motor:''};
    if(rota==='calculo')return painelLocal(d);
    throw new Error('Análise indisponível nesta versão.');
  }
  const res=await fetch('/api/'+rota,{method:d?'POST':'GET',signal,
    headers:d?{'Content-Type':'application/json'}:{},body:d?JSON.stringify(d):undefined});
  if(res.status===204)return;
  const json=await res.json();
  if(!res.ok)throw Object.assign(new Error(json.erro||'Falha de conexão.'),{status:res.status});
  return json;
}
function mostrar(){
  const a=painel.atual;
  $('atingimento').textContent=pct(a.percentual);
  $('distancia').textContent=painel.melhoria.pontos?'Faltam '+fmt(painel.melhoria.pontos)+' p.p.':'Meta alcançada';
  $('projecao').textContent=pct(painel.projecao.percentual);
  $('estimativa').textContent=dinheiro(painel.projecao.remuneracao)+' no mês';
  $('remuneracao').textContent=dinheiro(a.remuneracao);
  $('variavel').textContent=dinheiro(a.variavel);
  $('legendaBonus').textContent='Teto de '+pct(dados.teto);
  const l=painel.linhas.find(l=>l.nome===painel.prioridade);
  $('oportunidade').textContent=l?'Maior oportunidade · '+l.nome:'Metas individuais atingidas';
  $('detalhe').textContent=l?'Faltam '+fmt(l.falta)+' unidades para a meta individual.'+(l.porDia===null?' Período encerrado.':' Média mínima de '+fmt(l.porDia)+' por dia.'):'Compare cenários para avaliar o efeito de mudanças no desempenho.';
  desenhar();
  simulado();
}
function desenhar(){
  if(!painel)return;
  const impacto=vista==='impactoReais', valores=painel.linhas.map(l=>l[vista]);
  const formato=impacto?dinheiro:pct;
  const limite=impacto?Math.max(1,...valores):Math.max(120,...valores);
  const linhas=painel.linhas.map((l,i)=>l.nome+' '+formato(valores[i]));
  $('barras').setAttribute('aria-label',linhas.join(', '));
  $('legenda').textContent=impacto?'Variação isolada na remuneração':'Linha de referência da meta (100%)';
  if(!window.echarts){$('barras').textContent=linhas.join(' · ');return;}
  if(!grafico){
    grafico=echarts.init($('barras'),null,{renderer:'svg'});
    new ResizeObserver(()=>grafico.resize()).observe($('barras'));
    grafico.on('click',event=>{
      if(event.componentType!=='series')return;
      $('primeiro').value=event.dataIndex;
      $('primeiroFaixa').value=10;
      abrirSimulador();
    });
  }
  grafico.setOption({
    animation:movimento,animationDuration:350,animationDurationUpdate:260,
    textStyle:{fontFamily:'Manrope, sans-serif'},grid:{top:0,bottom:0,left:84,right:impacto?95:63},
    tooltip:{trigger:'item',confine:true,renderMode:'richText',backgroundColor:'#212224',borderWidth:0,
      textStyle:{color:'#fff',fontSize:12},formatter:v=>{
        const i=v.dataIndex,l=dados.indicadores[i];
        return linhas[i]+'\nAtual '+fmt(l.atual)+' de '+fmt(l.meta)+'\nPeso '+pct(l.peso)+'\nClique para simular';
      }},
    xAxis:{type:'value',min:0,max:limite,show:false},
    yAxis:[{type:'category',inverse:true,data:painel.linhas.map(l=>l.nome),axisLine:{show:false},axisTick:{show:false},
      axisLabel:{fontSize:12,fontWeight:700,color:'#303137',margin:12}},
      {type:'category',position:'right',inverse:true,data:valores.map(formato),axisLine:{show:false},
      axisTick:{show:false},axisLabel:{fontSize:12,fontWeight:800,margin:9,color:'#1b1c1d'}}],
    series:[{type:'bar',data:valores,barWidth:17,showBackground:true,backgroundStyle:{color:'#f0f1f3',borderRadius:10},
      itemStyle:{borderRadius:10,color:new echarts.graphic.LinearGradient(0,0,1,0,[{offset:0,color:'#ffe64c'},{offset:1,color:'#ffca06'}])},
      emphasis:{itemStyle:{color:'#ffb800'}},
      markLine:impacto?undefined:{silent:true,symbol:'none',lineStyle:{type:'dashed',width:1,color:'#817c65'},
        label:{show:false},data:[{xAxis:100}]}}]
  },true);
}
function simulado(){
  for(const id of cenarios){
    $(id+'Total').textContent=dinheiro(painel[id].remuneracao);
    $(id+'Indice').textContent=pct(painel[id].percentual)+' de atingimento';
  }
  const c=painel.comparacao;
  $('comparacao').textContent=c.melhor==='Empate'?'As duas estimativas são iguais.':c.melhor+' tem a maior estimativa, com '+dinheiro(c.diferenca)+' de diferença.';
}
async function calcular(rolar=false,simulando=false){
  const versao=++revisao;
  const e=entrada();
  $('erro').textContent='';
  try{
    const r=await api('calculo',e);
    if(versao!==revisao)return false;
    dados=e;painel=r;
    cancelar();
    if(simulando)simulado();else mostrar();
    introducao();
    if(rolar){
      avisar('Resultado atualizado');
      if(innerWidth<1021)$('resultados').scrollIntoView({behavior:movimento?'smooth':'instant'});
    }
    return true;
  }catch(err){
    if(versao===revisao)$(simulando?'comparacao':'erro').textContent=err.status?err.message:'Não foi possível calcular. Verifique a conexão.';
    return false;
  }
}
function exemplo(){
  cancelar();
  gerais.forEach(k=>$(k).value=padrao[k]);
  nomes.forEach((_,i)=>campos.forEach((k,j)=>$(k+i).value=padrao.linhas[i][j]));
  $('primeiro').value=-1;$('segundo').value=1;
  $('primeiroFaixa').value=10;$('segundoFaixa').value=20;
  pesos();
  return calcular();
}
let motorAtivo='';
function estado(online, motor=''){
  motorAtivo=motor;
  conectado=online;
  $('estado').classList.toggle('online',online);
  $('estado').textContent=online?'Análise disponível':'Análise indisponível';
  $('nomeAgente').textContent=motor.startsWith('AXIOMA')?'Feedback do AXIOMA':'Análise inteligente';
  $('origem').textContent=online?motor+' · Orquestração no servidor.':'Nenhum motor conectado.';
  $('latencia').textContent=online?'Motor e ferramentas':'Verificar disponibilidade';
  $('perguntar').hidden=!online;
  $('atalhos').hidden=!online;
}
function introducao(){
  $('dialogo').replaceChildren();
  if(typeof resumoLocal==='function'){resumoLocal(painel);return;}
  if(!conectado){
    criar('p',$('dialogo'),'A análise inteligente está indisponível. Você pode continuar calculando e simulando cenários.');
    const retry=criar('button',$('dialogo'),'Verificar conexão','borda');
    retry.onclick=verificar;
    return;
  }
  criar('p',$('dialogo'),'Qual resultado você quer entender?');
  criar('p',$('dialogo'),'Escolha uma pergunta ou escreva a sua. A análise usa os indicadores do último cálculo.');
  $('latencia').textContent='Motor e ferramentas';
  $('origem').textContent=motorAtivo+' · Orquestração no servidor.';
}
async function verificar(){
  try{const s=await api('estado');estado(s.disponivel,s.motor);}
  catch{estado(false);}
  introducao();
}
function carregando(valor){
  $('enviar').setAttribute('aria-label',valor?'Cancelar análise':'Enviar pergunta');
  icone($('enviar').firstElementChild,valor?'parar':'enviar');
  $('pergunta').required=!valor;
  $('pergunta').readOnly=valor;
  todos('#atalhos button').forEach(b=>b.disabled=valor);
}
function cancelar(){
  if(!ativo)return;
  const {id,controle}=ativo;
  ativo=null;
  controle.abort();
  api('cancelar',{id}).catch(()=>{});
  carregando(false);
  $('dialogo').querySelector('.espera')?.remove();
}
async function conversar(pergunta){
  if(ativo){cancelar();criar('p',$('dialogo'),'Análise cancelada.');return;}
  if(!pergunta.trim()||!dados||!conectado)return;
  if(JSON.stringify(entrada())!==JSON.stringify(dados)){avisar('Calcule os novos valores antes de perguntar.');return;}
  const caixa=$('dialogo');
  if(!caixa.querySelector('.minha'))caixa.replaceChildren();
  if(caixa.children.length>18)caixa.replaceChildren();
  const id=crypto.randomUUID(), controle=new AbortController();
  ativo={id,controle};carregando(true);
  $('pergunta').value='';
  criar('p',caixa,pergunta,'minha');
  const espera=criar('p',caixa,'Analisando os indicadores…','espera');
  caixa.scrollTop=caixa.scrollHeight;
  try{
    const r=await api('analise',{id,pergunta,entrada:dados},controle.signal);
    if(ativo?.id!==id)return;
    espera.remove();
    criar('p',caixa,r.resumo);
    criar('p',caixa,r.sugestao);
    const tempo=fmt(r.tempoMs/1000)+' s';
    criar('p',caixa,r.motor+' · '+tempo,'fonte');
    estado(true,r.motor);
    $('latencia').textContent=r.ferramentas.length+' ferramentas · '+tempo;
    $('origem').textContent=r.motor+' · Rota '+r.rota+' · Escolha '+r.acao+' · '+r.ferramentas.join(', ');
  }catch(err){
    if(ativo?.id!==id)return;
    espera.remove();
    if(err.status===503||!err.status){estado(false);introducao();}
    else criar('p',caixa,err.message,'erro');
  }finally{
    if(ativo?.id===id){ativo=null;carregando(false);}
    caixa.scrollTop=caixa.scrollHeight;
  }
}
async function abrirSimulador(){
  if(!$('formulario').reportValidity())return;
  if(!await calcular())return;
  $('cenarios').showModal();
}
$('variacoes').oninput=()=>{
  ajustes();clearTimeout(atraso);revisao++;
  $('comparacao').textContent='Calculando…';
  atraso=setTimeout(()=>calcular(false,true),190);
};
$('formulario').oninput=()=>{pesos();revisao++;$('erro').textContent='';};
$('formulario').onsubmit=e=>{e.preventDefault();calcular(true);};
$('exemplo').onclick=async()=>{if(await exemplo())avisar('Dados fictícios carregados');};
$('limpar').onclick=()=>{
  cancelar();revisao++;
  for(const id of ['dias','fixo','bonus','atual0','atual1','atual2','meta0','meta1','meta2'])$(id).value='';
  $('erro').textContent='Preencha os campos para substituir o último cálculo.';
  $('dias').focus();
};
$('geral').onclick=()=>$('resultados').scrollIntoView({behavior:movimento?'smooth':'instant',block:'center'});
$('simular').onclick=abrirSimulador;
$('ajuda').onclick=()=>$('guia').showModal();
$('perguntar').onsubmit=e=>{e.preventDefault();conversar($('pergunta').value);};
todos('[data-fechar]').forEach(b=>b.onclick=()=>b.closest('dialog').close());
todos('dialog').forEach(d=>d.onclick=e=>{
  const r=d.getBoundingClientRect();
  if(e.target===d&&(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom))d.close();
});
todos('#atalhos button').forEach(b=>b.onclick=()=>conversar(b.textContent));
todos('[data-vista]').forEach(b=>b.onclick=()=>{
  vista=b.dataset.vista;
  todos('[data-vista]').forEach(item=>item.setAttribute('aria-pressed',String(item===b)));
  desenhar();
});
Promise.all([exemplo(),verificar()]).then(()=>document.fonts.ready.then(desenhar));
