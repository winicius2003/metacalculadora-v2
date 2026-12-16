package br.dev.meta;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.*;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

@Component
class ModeloLocal implements ChatModel {
    record Estado(boolean disponivel, String motor, String modo) {}
    record Origem(String motor, String modo) {}
    private final ObjectMapper json;
    private final String chave;
    private final URI raiz;
    private final boolean ativa;
    private final HttpClient cliente = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(Duration.ofMillis(600)).build();

    ModeloLocal(ObjectMapper json, @Value("${CHAVE:}") String chave, @Value("${PORTAPONTE:18096}") int porta,
                @Value("${IA:nao}") String ia) {
        this.json=json;
        this.chave=chave;
        ativa = ia.equals("sim") && chave.length()>=32;
        raiz=URI.create("http://127.0.0.1:"+porta+"/");
    }

    boolean ativa() { return ativa; }

    private HttpRequest pedido(String rota, String corpo, int segundos) {
        return HttpRequest.newBuilder(raiz.resolve(rota)).header("Authorization","Bearer "+chave)
            .header("Content-Type","application/json").timeout(Duration.ofSeconds(segundos))
            .POST(HttpRequest.BodyPublishers.ofString(corpo)).build();
    }

    private String enviar(String rota, String corpo, int segundos) {
        if (!ativa) throw new Indisponivel();
        try {
            var resposta = cliente.send(pedido(rota,corpo,segundos),HttpResponse.BodyHandlers.ofString());
            if (resposta.statusCode()!=200 || resposta.body().length()>1024) throw new Indisponivel();
            return resposta.body();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new Indisponivel();
        } catch (Exception ex) {
            throw new Indisponivel();
        }
    }

    Estado estado() {
        try {
            Origem o=json.readValue(enviar("estado","{}",2),Origem.class);
            conferir(o.motor(),o.modo());
            return new Estado(true,o.motor(),o.modo());
        } catch (Exception ex) {
            return new Estado(false,"",ativa?"indisponivel":"desativado");
        }
    }

    static void conferir(String motor,String modo) {
        if (!Set.of("hibrido","experimental","alternativo").contains(modo)
            || !motor.matches("[a-zA-Z0-9 .+:·_-]{3,100}")
            || (modo.equals("hibrido") && !motor.startsWith("Motor local + "))
            || (modo.equals("experimental") && !motor.equals("Motor local experimental"))
            || (modo.equals("alternativo") && motor.contains("Motor local"))) throw new Indisponivel();
    }

    @Override public ChatResponse call(Prompt prompt) {
        var conteudo=enviar("analisar",prompt.getContents(),23);
        return new ChatResponse(List.of(new Generation(new AssistantMessage(conteudo))));
    }

    void cancelar(UUID id) {
        if (ativa) cliente.sendAsync(pedido("cancelar","{\"id\":\""+id+"\"}",2),HttpResponse.BodyHandlers.discarding());
    }
}

class Indisponivel extends RuntimeException {}
class Ocupado extends RuntimeException {}
