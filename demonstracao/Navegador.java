package br.dev.meta;

import java.math.BigDecimal;
import java.util.ArrayList;
import org.teavm.jso.JSExport;
import static br.dev.meta.Calculadora.*;

/** Converte valores do formulário em objetos do mesmo motor usado pela API. */
public final class Navegador {
    private static BigDecimal valor(String texto) {
        return new BigDecimal(texto);
    }

    private static Ajuste ajuste(String[] campos, int posicao) {
        return new Ajuste(valor(campos[posicao]), Integer.valueOf(campos[posicao+1]));
    }

    private static String total(Total t) {
        return "[" + t.percentual() + "," + t.variavel() + "," + t.remuneracao() + "]";
    }

    @JSExport
    public static String calcularMeta(String texto) {
        String[] campos=texto.split("[|]");
        var itens=new ArrayList<Indicador>();
        for (int i=5; i<14; i+=3) {
            itens.add(new Indicador(valor(campos[i]),valor(campos[i+1]),valor(campos[i+2])));
        }
        var e=new Entrada(Integer.valueOf(campos[0]),Integer.valueOf(campos[1]),
            valor(campos[2]),valor(campos[3]),valor(campos[4]),itens,ajuste(campos,14),ajuste(campos,16));
        Painel p;
        try {
            p=new Calculadora().calcular(e);
        } catch (IllegalArgumentException erro) {
            return erro.getMessage();
        }
        // O formato compacto só contém números e rótulos fixos definidos pelo motor.
        StringBuilder b=new StringBuilder("[");
        b.append(total(p.atual())).append(',').append(total(p.projecao())).append(',')
            .append(total(p.primeiro())).append(',').append(total(p.segundo())).append(",[\"")
            .append(p.comparacao().melhor()).append("\",").append(p.comparacao().diferenca()).append("],[");
        for(int i=0;i<p.linhas().size();i++) {
            var l=p.linhas().get(i);
            if (i>0) b.append(',');
            b.append("[\"").append(l.nome()).append("\",").append(l.percentual()).append(',')
                .append(l.projetado()).append(',').append(l.falta()).append(',').append(l.lacuna())
                .append(',').append(l.porDia()).append(',').append(l.impactoPontos()).append(',')
                .append(l.impactoReais()).append(']');
        }
        var m=p.melhoria();
        return b.append("],[").append(m.pontos()).append(',').append(m.aumento()).append(',')
            .append(m.diasRestantes()).append("],")
            .append(p.prioridade()==null ? "null" : "\""+p.prioridade()+"\"").append(']').toString();
    }
}
