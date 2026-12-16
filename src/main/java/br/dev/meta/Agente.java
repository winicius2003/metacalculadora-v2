package br.dev.meta;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

import static br.dev.meta.Calculadora.*;
import static java.math.BigDecimal.valueOf;

@Service
class Agente {
    record Pedido(@NotNull UUID id, @NotBlank @Size(max=180)
        @jakarta.validation.constraints.Pattern(regexp="[\\p{L}0-9 ?!%.,+()\\-]+") String pergunta, @NotNull @Valid Entrada entrada) {}
    record Decisao(String motor, String modo, String rota, String acao) {}
    record Resposta(String resumo, String sugestao, String motor, String modo, String rota,
                    String acao, long tempoMs, List<String> ferramentas) {}

    private final Calculadora calc;
    private final ChatModel modelo;
    private final ObjectMapper json;
    private static final Locale BR = Locale.forLanguageTag("pt-BR");
    private static final Pattern VALOR = Pattern.compile("([+-]?[0-9]{1,3}(?:[,.][0-9]{1,2})?)\\s*%");
    private static final Pattern ALVO = Pattern.compile("\\bindicador ([abc])\\b");

    Agente(Calculadora calc, ChatModel modelo, ObjectMapper json) {
        this.calc=calc;
        this.modelo=modelo;
        this.json=json;
    }

    private static String numero(BigDecimal n) {
        return String.format(BR,"%,.2f",n).replaceFirst(",00$","");
    }

    private static String reais(BigDecimal n) { return String.format(BR,"R$ %,.2f",n); }

    // A pergunta original fica no controlador. Só objetivos conhecidos chegam ao modelo.
    private static String intencao(String q) {
        if (q.matches(".*(ignor|instru|sistema|segredo|arquivo|prompt|senha|comando|script|execut|chave|token|politica|admin|regra).*"))
            throw new IllegalArgumentException("Use apenas perguntas sobre os indicadores.");
        if (q.contains("%") || q.matches(".*(aument|reduz|diminu|crescer|simul).*")) return "simular";
        if (q.matches(".*(compar|cenari|estimativa).*")) return "comparar";
        if (q.matches(".*(falta|preciso|distancia|atingir|alcancar).*")) return "distancia";
        if (q.matches(".*(proje|ritmo|fechar|fechamento|final do).*")) return "projetar";
        if (q.matches(".*(indicador|oportun|melhor|priori|foco|gargalo).*")) return "priorizar";
        if (q.matches(".*(meta|resultado|analise|desempenho|resumo|remuneracao|bonus).*")) return "analisar";
        throw new IllegalArgumentException("Pergunte sobre metas, ritmo, indicadores ou cenários.");
    }

    private static Ajuste ajuste(String q, Entrada e) {
        var m=VALOR.matcher(q);
        if (!m.find()) {
            if (q.contains("%") || q.matches(".*[0-9].*")) throw new IllegalArgumentException("Informe uma variação em %.");
            return e.primeiro();
        }
        if (m.start()>0 && "0123456789.,".indexOf(q.charAt(m.start()-1))>=0)
            throw new IllegalArgumentException("Percentual inválido.");
        var p=new BigDecimal(m.group(1).replace(',','.'));
        if (q.matches(".*(cair|diminu|reduz|menos|queda|perder|baix).*")) p=p.abs().negate();
        if (m.find() || p.compareTo(valueOf(-100))<0 || p.compareTo(valueOf(200))>0)
            throw new IllegalArgumentException("Use uma variação de -100% a 200%.");
        var alvo=ALVO.matcher(q);
        int k=alvo.find()?alvo.group(1).charAt(0)-'a':-1;
        if (alvo.find()) throw new IllegalArgumentException("Escolha um indicador ou o conjunto.");
        return new Ajuste(p,k);
    }

    private static String distancia(Melhoria m, Total atual) {
        if (m.pontos().signum()==0 && atual.percentual().compareTo(CEM)>=0)
            return "Você já atingiu a meta geral, com "+numero(atual.percentual())+"%.";
        String detalhe=m.aumento()==null?"Ainda não há base para estimar crescimento relativo." :
            "Mantendo a mesma proporção entre os indicadores, o aumento necessário é de "+numero(m.aumento())+"%.";
        return "Faltam "+numero(m.pontos())+" pontos percentuais para a meta geral. "+detalhe;
    }

    private static String foco(Linha l) {
        return l.nome()+" tem a maior lacuna ponderada. Faltam "+numero(l.falta())+
            " unidades para a meta individual, o equivalente a "+numero(l.lacuna())+" pontos na média.";
    }

    Resposta analisar(Pedido pedido) {
        long inicio=System.nanoTime();
        Entrada e=pedido.entrada();
        validar(e);
        String q=Normalizer.normalize(pedido.pergunta().toLowerCase(Locale.ROOT),Normalizer.Form.NFD)
            .replaceAll("\\p{M}","").strip().replaceAll(" +"," ");
        String tipo=intencao(q);
        List<String> ferramentas=new ArrayList<>(6);
        Total atual=calc.calculatePerformance(e);
        ferramentas.add("calculatePerformance");
        List<Linha> linhas=calc.identifyPerformanceGaps(e);
        ferramentas.add("identifyPerformanceGaps");
        String prioridade=calc.prioridade(linhas);
        Linha principal=linhas.stream().filter(l->l.nome().equals(prioridade)).findFirst().orElse(null);
        Melhoria m=calc.calculateRequiredImprovement(e);
        ferramentas.add("calculateRequiredImprovement");
        Total proj=calc.projectPeriodResult(e);
        ferramentas.add("projectPeriodResult");
        String projecao=(m.diasRestantes()==0?"Período encerrado. Resultado de ":"No ritmo atual, a projeção é de ")
            +numero(proj.percentual())+"%, com remuneração estimada em "+reais(proj.remuneracao())+".";
        var opcoes=new LinkedHashMap<String,String>();
        String resumo, objetivo;
        switch(tipo) {
            case "simular" -> {
                Ajuste a=ajuste(q,e);
                Total sim=calc.simulateScenario(e,a);
                ferramentas.add("simulateScenario");
                var diferenca=calc.compareScenarios(sim,atual);
                ferramentas.add("compareScenarios");
                String alvo=a.indice()==-1?"todos os indicadores":"o "+linhas.get(a.indice()).nome();
                objetivo="Analise o efeito da variação de "+numero(a.percentual())+"% sobre "+alvo;
                resumo="Com uma variação de "+numero(a.percentual())+"% em "+alvo+", o atingimento seria de "
                    +numero(sim.percentual())+"% e a estimativa seria "+reais(sim.remuneracao())+".";
                opcoes.put("simular",diferenca.diferenca().signum()==0?"A estimativa permanece igual. Confira o teto e o bônus configurados.":
                    "A variação representa "+reais(diferenca.diferenca())+(sim.remuneracao().compareTo(atual.remuneracao())>0?" a mais.":" a menos."));
            }
            case "comparar" -> {
                var um=calc.simulateScenario(e,e.primeiro());
                var dois=calc.simulateScenario(e,e.segundo());
                ferramentas.add("simulateScenario");
                var c=calc.compareScenarios(um,dois);
                ferramentas.add("compareScenarios");
                objetivo="Compare as estimativas dos dois cenários.";
                resumo=c.melhor().equals("Empate")?"Os dois cenários empatam em "+reais(um.remuneracao())+".":
                    "O "+c.melhor()+" tem a melhor estimativa. A diferença é de "+reais(c.diferenca())+".";
                opcoes.put("comparar","O cenário 1 estima "+reais(um.remuneracao())+" e o cenário 2, "+reais(dois.remuneracao())+".");
            }
            case "distancia" -> {
                objetivo="Explique como alcançar a meta geral.";
                resumo=distancia(m,atual);
                var alvo=ALVO.matcher(q);
                if (alvo.find()) {
                    var l=linhas.get(alvo.group(1).charAt(0)-'a');
                    resumo=l.nome()+" atingiu "+numero(l.percentual())+"%. Faltam "+numero(l.falta())+" unidades para a meta individual.";
                }
            }
            case "priorizar" -> {
                objetivo="Identifique a maior oportunidade de melhoria.";
                resumo=principal==null?"Todos os indicadores já atingiram suas metas.":foco(principal);
            }
            case "projetar" -> {
                objetivo="Analise como melhorar o resultado projetado.";
                resumo=projecao;
            }
            default -> {
                objetivo="Analise o desempenho e indique um próximo passo para o período.";
                resumo="Atingimento de "+numero(atual.percentual())+"%. "+projecao;
            }
        }
        if (atual.percentual().compareTo(e.teto())>=0)
            opcoes.put("teto","Você atingiu o teto do bônus. Ele permanece em "+reais(atual.variavel())+" enquanto o índice estiver acima desse limite.");
        if (m.diasRestantes()==0)
            opcoes.put("revisar","O período terminou. Use o simulador para revisar os pesos e planejar o próximo ciclo.");
        else if (principal!=null) {
            opcoes.put("foco","Priorize o "+prioridade+". Para chegar à meta dele, distribua "+numero(principal.falta())+
                " unidades nos "+m.diasRestantes()+" dias restantes.");
            if (m.aumento()==null) opcoes.put("iniciar","Comece pelo "+prioridade+", com o maior peso entre as metas em aberto.");
            else opcoes.put("ritmo","Para fechar a meta do "+prioridade+", faça pelo menos "+numero(principal.porDia())+
                " unidades por dia nos "+m.diasRestantes()+" dias restantes.");
        } else {
            opcoes.put("preservar","Todos os indicadores atingiram a meta. Confira no simulador quanto uma queda mudaria o bônus.");
            opcoes.put("revisar","Use a simulação para avaliar a margem de cada indicador antes de rever as metas.");
        }
        String fatos="Atingimento "+numero(atual.percentual())+"%. Projeção "+numero(proj.percentual())+
            "%. Dias restantes "+m.diasRestantes()+". Maior lacuna "+Objects.toString(prioridade,"nenhuma")+
            ". "+resumo+" "+String.join(" ",opcoes.keySet());
        try {
            String corpo=json.writeValueAsString(Map.of("id",pedido.id(),"objetivo",objetivo,"fatos",fatos,"opcoes",opcoes.keySet()));
            var saida=modelo.call(new Prompt(corpo)).getResult().getOutput().getText();
            var d=json.readValue(saida,Decisao.class);
            ModeloLocal.conferir(d.motor(),d.modo());
            if (!opcoes.containsKey(d.acao()) || !Set.of("reason","chat","specialist","direta").contains(d.rota()))
                throw new Indisponivel();
            return new Resposta(resumo,opcoes.get(d.acao()),d.motor(),d.modo(),d.rota(),d.acao(),
                (System.nanoTime()-inicio)/1_000_000,List.copyOf(ferramentas));
        } catch (Exception ex) {
            throw new Indisponivel();
        }
    }
}
