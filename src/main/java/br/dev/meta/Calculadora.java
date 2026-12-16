package br.dev.meta;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

import static java.math.BigDecimal.*;

@Service
public class Calculadora {
    static final BigDecimal CEM = valueOf(100);
    static final RoundingMode MEIO = RoundingMode.HALF_UP;
    static final int PRECISAO = 24;

    public record Indicador(
        @NotNull @Digits(integer=8,fraction=2) @PositiveOrZero BigDecimal atual,
        @NotNull @Digits(integer=8,fraction=2) @Positive BigDecimal meta,
        @NotNull @Digits(integer=3,fraction=2) @DecimalMin("0.01") @Max(100) BigDecimal peso
    ) {}

    public record Ajuste(
        @NotNull @Digits(integer=3,fraction=2) @Min(-100) @Max(200) BigDecimal percentual,
        @NotNull @Min(-1) @Max(2) Integer indice
    ) {}

    public record Entrada(
        @NotNull @Min(1) @Max(31) Integer dias,
        @NotNull @Min(1) @Max(31) Integer periodo,
        @NotNull @PositiveOrZero @Digits(integer=7,fraction=2) BigDecimal fixo,
        @NotNull @PositiveOrZero @Digits(integer=7,fraction=2) BigDecimal bonus,
        @NotNull @Min(100) @Max(300) @Digits(integer=3,fraction=2) BigDecimal teto,
        @NotNull @Size(min=3,max=3) List<@NotNull @Valid Indicador> indicadores,
        @NotNull @Valid Ajuste primeiro,
        @NotNull @Valid Ajuste segundo
    ) {}

    public record Total(BigDecimal percentual, BigDecimal variavel, BigDecimal remuneracao) {}
    public record Linha(String nome, BigDecimal percentual, BigDecimal projetado, BigDecimal falta,
                        BigDecimal lacuna, BigDecimal porDia, BigDecimal impactoPontos,
                        BigDecimal impactoReais) {}
    public record Melhoria(BigDecimal pontos, BigDecimal aumento, int diasRestantes) {}
    public record Comparacao(String melhor, BigDecimal diferenca) {}
    public record Painel(Total atual, Total projecao, Total primeiro, Total segundo, Comparacao comparacao,
                         List<Linha> linhas, Melhoria melhoria, String prioridade) {}

    public Painel calcular(Entrada e) {
        validar(e);
        Total atual = calculatePerformance(e);
        Total um = simulateScenario(e, e.primeiro());
        Total dois = simulateScenario(e, e.segundo());
        List<Linha> linhas = identifyPerformanceGaps(e);
        return new Painel(atual, projectPeriodResult(e), um, dois, compareScenarios(um, dois), linhas,
            calculateRequiredImprovement(e), prioridade(linhas));
    }

    static void validar(Entrada e) {
        if (e.dias() > e.periodo()) throw new IllegalArgumentException("Dias realizados excedem o período.");
        if (e.indicadores().stream().map(Indicador::peso).reduce(ZERO, BigDecimal::add).compareTo(CEM)!=0)
            throw new IllegalArgumentException("Os pesos precisam somar 100%.");
    }

    static BigDecimal arredondar(BigDecimal x) { return x.setScale(2, MEIO); }

    private BigDecimal pontos(Indicador i) {
        return i.atual().multiply(i.peso()).divide(i.meta(), PRECISAO, MEIO);
    }

    // A fração preserva dízimas até a última divisão, inclusive ao arredondar para cima.
    private record Fracao(BigDecimal numerador, BigDecimal denominador) {
        Fracao somar(BigDecimal valor, BigDecimal divisor) {
            return new Fracao(numerador.multiply(divisor).add(valor.multiply(denominador)),
                denominador.multiply(divisor));
        }
    }

    private Fracao soma(Entrada e, Ajuste ajuste) {
        var s=new Fracao(ZERO, ONE);
        for (int k=0;k<3;k++) {
            Indicador i=e.indicadores().get(k);
            BigDecimal n=i.atual().multiply(i.peso());
            if (ajuste!=null && (ajuste.indice()==-1 || ajuste.indice()==k))
                n=n.multiply(CEM.add(ajuste.percentual())).movePointLeft(2);
            s=s.somar(n, i.meta());
        }
        return s;
    }

    private Total total(Entrada e, Fracao f) {
        BigDecimal limite=e.teto().multiply(f.denominador());
        BigDecimal variavel=e.bonus().multiply(f.numerador().min(limite))
            .divide(f.denominador().multiply(CEM),2,MEIO);
        return new Total(f.numerador().divide(f.denominador(),2,MEIO),variavel,arredondar(e.fixo().add(variavel)));
    }

    public Total calculatePerformance(Entrada e) { return total(e,soma(e,null)); }

    public Total projectPeriodResult(Entrada e) {
        var s=soma(e,null);
        return total(e,new Fracao(s.numerador().multiply(valueOf(e.periodo())),
            s.denominador().multiply(valueOf(e.dias()))));
    }

    public Total simulateScenario(Entrada e, Ajuste a) { return total(e,soma(e,a)); }

    public Comparacao compareScenarios(Total um, Total dois) {
        var diferenca = um.remuneracao().subtract(dois.remuneracao());
        return new Comparacao(switch(diferenca.signum()) {
            case 1 -> "Cenário 1";
            case -1 -> "Cenário 2";
            default -> "Empate";
        }, diferenca.abs());
    }

    public List<Linha> identifyPerformanceGaps(Entrada e) {
        int restantes = e.periodo()-e.dias();
        Total atual = calculatePerformance(e);
        return IntStream.range(0,3).mapToObj(k -> {
            var i=e.indicadores().get(k);
            BigDecimal p=i.atual().multiply(CEM).divide(i.meta(),PRECISAO,MEIO);
            BigDecimal falta=i.meta().subtract(i.atual()).max(ZERO);
            var sensibilidade=simulateScenario(e,new Ajuste(TEN,k));
            return new Linha("Indicador "+(char)('A'+k),arredondar(p),i.atual().multiply(CEM).multiply(valueOf(e.periodo())).divide(i.meta().multiply(valueOf(e.dias())),2,MEIO),
                arredondar(falta), i.peso().subtract(pontos(i)).max(ZERO).setScale(6,MEIO),
                restantes==0 ? null : falta.divide(valueOf(restantes),2,RoundingMode.CEILING),
                sensibilidade.percentual().subtract(atual.percentual()),
                sensibilidade.remuneracao().subtract(atual.remuneracao()));
        }).toList();
    }

    public String prioridade(List<Linha> linhas) {
        return linhas.stream().filter(l -> l.lacuna().signum()>0)
            .max(Comparator.comparing(Linha::lacuna)).map(Linha::nome).orElse(null);
    }

    public Melhoria calculateRequiredImprovement(Entrada e) {
        var s=soma(e,null);
        BigDecimal falta=CEM.multiply(s.denominador()).subtract(s.numerador()).max(ZERO);
        BigDecimal aumento=s.numerador().signum()==0 ? null :
            falta.multiply(CEM).divide(s.numerador(),2,RoundingMode.CEILING);
        return new Melhoria(falta.divide(s.denominador(),2,RoundingMode.CEILING),aumento,e.periodo()-e.dias());
    }
}
