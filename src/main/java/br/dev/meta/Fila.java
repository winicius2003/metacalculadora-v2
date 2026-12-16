package br.dev.meta;

import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;
import java.util.UUID;
import java.util.concurrent.*;

@Service
class Fila {
    private record Tarefa(String visitante, FutureTask<Agente.Resposta> trabalho) {}
    private final ConcurrentMap<UUID,Tarefa> tarefas=new ConcurrentHashMap<>();
    private final ThreadPoolExecutor fila=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(2),new ThreadPoolExecutor.AbortPolicy());
    private final Agente agente;
    private final ModeloLocal modelo;

    Fila(Agente agente, ModeloLocal modelo) { this.agente=agente; this.modelo=modelo; }

    Agente.Resposta atender(String visitante, Agente.Pedido p) {
        if (!modelo.ativa()) throw new Indisponivel();
        var trabalho=new FutureTask<>(()->agente.analisar(p));
        var tarefa=new Tarefa(visitante,trabalho);
        if (tarefas.putIfAbsent(p.id(),tarefa)!=null) throw new Ocupado();
        try {
            fila.execute(trabalho);
            return trabalho.get(25,TimeUnit.SECONDS);
        } catch (RejectedExecutionException ex) {
            throw new Ocupado();
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof IllegalArgumentException erro) throw erro;
            throw new Indisponivel();
        } catch (InterruptedException | CancellationException | TimeoutException ex) {
            cancelar(visitante,p.id());
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new Indisponivel();
        } finally {
            tarefas.remove(p.id(),tarefa);
        }
    }

    void cancelar(String visitante, UUID id) {
        var t=tarefas.get(id);
        if (t!=null && t.visitante().equals(visitante) && t.trabalho().cancel(true)) {
            if (!fila.remove(t.trabalho())) modelo.cancelar(id);
        }
    }

    int espera() { return fila.getQueue().size(); }

    @PreDestroy void parar() { fila.shutdownNow(); }
}
