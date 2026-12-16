package br.dev.meta;

import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.MapperFeature;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api")
class Api {
    private final Calculadora calculadora;
    private final Fila fila;
    private final ModeloLocal modelo;
    Api(Calculadora c, Fila f, ModeloLocal m) { calculadora=c; fila=f; modelo=m; }

    @Bean static Jackson2ObjectMapperBuilderCustomizer restringir() {
        return builder -> builder.featuresToDisable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .postConfigurer(m -> m.getFactory().setStreamReadConstraints(
                StreamReadConstraints.builder().maxNumberLength(16).maxNestingDepth(6).maxStringLength(4096).build()));
    }

    @PostMapping("/calculo")
    Calculadora.Painel calcular(@RequestBody @Valid Calculadora.Entrada e) {
        return calculadora.calcular(e);
    }

    @GetMapping("/estado")
    ModeloLocal.Estado estado() { return modelo.estado(); }

    @PostMapping("/analise")
    Agente.Resposta analisar(@RequestBody @Valid Agente.Pedido p, HttpServletRequest r) {
        return fila.atender((String)r.getAttribute("visitante"),p);
    }

    record Cancelamento(@NotNull UUID id) {}
    @PostMapping("/cancelar")
    ResponseEntity<Void> cancelar(@RequestBody @Valid Cancelamento c, HttpServletRequest r) {
        fila.cancelar((String)r.getAttribute("visitante"),c.id());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<?> incorreto(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("erro",ex.getMessage()));
    }

    @ExceptionHandler(Ocupado.class)
    ResponseEntity<?> ocupado() {
        return ResponseEntity.status(429).body(Map.of("erro","Fila cheia. Tente novamente em instantes."));
    }

    @ExceptionHandler(Indisponivel.class)
    ResponseEntity<?> indisponivel() {
        return ResponseEntity.status(503).body(Map.of("erro","Análise inteligente indisponível. A calculadora continua funcionando."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> invalido() {
        return ResponseEntity.badRequest().body(Map.of("erro","Confira os campos e os limites permitidos."));
    }
}
