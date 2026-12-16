package br.dev.meta;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
import static br.dev.meta.Calculadora.*;

class CalculadoraTest {
    private final Calculadora c=new Calculadora();
    static Entrada exemplo() {
        try { return new ObjectMapper().readValue(Path.of("testes/exemplo.json").toFile(),Entrada.class); }
        catch (Exception ex) { throw new AssertionError(ex); }
    }
    static BigDecimal n(String numero) { return new BigDecimal(numero); }
    static Entrada uniforme(int dias, String valor, String meta, String bonus) {
        var e=exemplo();
        return new Entrada(dias,30,e.fixo(),n(bonus),e.teto(),
            e.indicadores().stream().map(i->new Indicador(n(valor),n(meta),i.peso())).toList(),e.primeiro(),e.segundo());
    }
    @Test void ponderaSemArredondarAntesDaHora() {
        var p=c.calcular(exemplo());
        assertThat(p.atual().percentual()).isEqualByComparingTo("91.65");
        assertThat(p.atual().variavel()).isEqualByComparingTo("1833");
        assertThat(p.atual().remuneracao()).isEqualByComparingTo("5033");
        assertThat(p.projecao().percentual()).isEqualByComparingTo("130.93");
        assertThat(p.projecao().remuneracao()).isEqualByComparingTo("5818.57");
        assertThat(p.linhas().get(1).percentual()).isEqualByComparingTo("75");
        assertThat(p.melhoria().pontos()).isEqualByComparingTo("8.35");
        assertThat(p.melhoria().aumento()).isEqualByComparingTo("9.12");
    }
    @Test void distingueOportunidadeDeSensibilidade() {
        var p=c.calcular(exemplo());
        assertThat(p.prioridade()).isEqualTo("Indicador B");
        assertThat(p.linhas().get(1).lacuna()).isEqualByComparingTo("8.75");
        assertThat(p.linhas().get(1).porDia()).isEqualByComparingTo("22.23");
        assertThat(p.linhas().get(0).impactoReais()).isEqualByComparingTo("76.80");
    }
    @Test void cenariosIndependentes() {
        var p=c.calcular(exemplo());
        assertThat(p.primeiro().remuneracao()).isEqualByComparingTo("5216.30");
        assertThat(p.segundo().remuneracao()).isEqualByComparingTo("5138");
        assertThat(p.comparacao().diferenca()).isEqualByComparingTo("78.30");
        assertThat(p.comparacao().melhor()).isEqualTo("Cenário 1");
        assertThat(c.compareScenarios(p.segundo(),p.primeiro()).melhor()).isEqualTo("Cenário 2");
    }
    @Test void limitaSomenteOBonus() {
        var p=c.calcular(uniforme(15,"2","1","1000"));
        assertThat(p.projecao().percentual()).isEqualByComparingTo("400");
        assertThat(p.projecao().remuneracao()).isEqualByComparingTo("4700");
        assertThat(p.comparacao().melhor()).isEqualTo("Empate");
        assertThat(p.prioridade()).isNull();
    }
    @Test void valorZeroEEncerramento() {
        var p=c.calcular(uniforme(30,"0","3","1"));
        assertThat(p.melhoria().aumento()).isNull();
        assertThat(p.projecao()).isEqualTo(p.atual());
        assertThat(p.linhas().getFirst().porDia()).isNull();
        assertThat(p.atual().remuneracao()).isEqualByComparingTo("3200");
    }
    @Test void meioCentavoArredondaParaCima() {
        assertThat(c.calcular(uniforme(10,"1","2","0.01")).atual().variavel()).isEqualByComparingTo("0.01");
    }
    @Test void tercoExato() {
        var p=c.calcular(uniforme(10,"1","3","1200"));
        assertThat(p.melhoria().aumento()).isEqualByComparingTo("200");
        assertThat(p.projecao().percentual()).isEqualByComparingTo("100");
    }
    @Test void recusaDiasExcedentes() {
        assertThatIllegalArgumentException().isThrownBy(()->c.calcular(uniforme(31,"3","4","1")));
    }
    @Test void perdaIntegralMantemFixo() {
        var e=exemplo();
        assertThat(c.simulateScenario(e,new Ajuste(n("-100"),-1)).remuneracao()).isEqualByComparingTo(e.fixo());
    }
}
