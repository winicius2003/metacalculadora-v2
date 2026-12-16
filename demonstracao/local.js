'use strict';
// A camada do navegador apenas serializa a entrada e dá nomes aos campos do Java.
function totalLocal([percentual,variavel,remuneracao]) {
  return {percentual,variavel,remuneracao};
}
function painelLocal(e) {
  const campos=[e.dias,e.periodo,e.fixo,e.bonus,e.teto,
    ...e.indicadores.flatMap(i=>[i.atual,i.meta,i.peso]),
    e.primeiro.percentual,e.primeiro.indice,e.segundo.percentual,e.segundo.indice];
  const resultado=calcularMeta(campos.join('|'));
  if(!resultado.startsWith('[')) throw Object.assign(new Error(resultado),{status:400});
  const [atual,projecao,primeiro,segundo,[melhor,diferenca],itens,[pontos,aumento,diasRestantes],prioridade]=JSON.parse(resultado);
  return {atual:totalLocal(atual),projecao:totalLocal(projecao),primeiro:totalLocal(primeiro),
    segundo:totalLocal(segundo),comparacao:{melhor,diferenca},prioridade,melhoria:{pontos,aumento,diasRestantes},
    linhas:itens.map(([nome,percentual,projetado,falta,lacuna,porDia,impactoPontos,impactoReais])=>
      ({nome,percentual,projetado,falta,lacuna,porDia,impactoPontos,impactoReais}))};
}
function resumoLocal(p) {
  $('nomeAgente').textContent='Comparação de cenários';
  $('estado').textContent='IA indisponível nesta versão';
  $('tecnico').hidden=true;
  $('dialogo').style.cssText='display:flex;flex-direction:column;gap:13px;flex:1 0 auto;margin:16px 0 0';
  const caixa=$('dialogo');
  if(!p)return;
  for(const [k,id] of cenarios.entries()){
    const a=dados[id], bloco=criar('div',caixa);
    bloco.style.cssText='display:grid;grid-template-columns:1fr auto;gap:4px 7px;border-bottom:1px solid #e7e7e7;padding-bottom:12px';
    criar('b',bloco,'Cenário '+(k+1));
    criar('strong',bloco,dinheiro(p[id].remuneracao)).style.fontSize='17px';
    criar('small',bloco,(a.indice===-1?'Todos os indicadores':'Indicador '+nomes[a.indice])+' · '+(a.percentual>0?'+':'')+pct(a.percentual));
    criar('small',bloco,pct(p[id].percentual)).style.textAlign='right';
  }
  const c=p.comparacao;
  criar('p',caixa,c.melhor==='Empate'?'Os dois cenários têm a mesma estimativa.':c.melhor+' tem a maior estimativa, com '+dinheiro(c.diferenca)+' de diferença.').style.fontWeight='700';
  const botao=criar('button',caixa,'Ajustar cenários','borda');
  botao.onclick=abrirSimulador;
  botao.style.marginTop='auto';
  const link=criar('a',caixa,'Ver projeto e integração com AXIOMA ↗');
  link.href='https://github.com/winicius2003/metacalculadora-v2';
  link.style.cssText='text-align:center;font-size:12px;color:#5b5c62;text-underline-offset:3px';
}
