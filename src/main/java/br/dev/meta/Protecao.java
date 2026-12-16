package br.dev.meta;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;
import java.net.URI;
import java.util.*;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE+5)
class Protecao extends OncePerRequestFilter {
    private static final Set<String> PUBLICO = Set.of("/", "/index.html", "/painel.css", "/painel.js",
        "/marca.svg", "/manrope.woff2", "/webjars/echarts/6.1.0/dist/echarts.min.js", "/api/estado");
    private static final Set<String> ROTAS = Set.of("/api/calculo","/api/analise","/api/cancelar");
    private final Map<String,int[]> visitas=new HashMap<>();
    private final boolean tunel;
    private long minuto;
    private int total;
    Protecao(@Value("${TUNEL:nao}") String tunel) { this.tunel="sim".equals(tunel); }

    synchronized boolean permitir(String ip, String rota, long agora) {
        if (agora!=minuto) { minuto=agora; visitas.clear(); total=0; }
        if (visitas.size()>=4096 && !visitas.containsKey(ip)) return false;
        int[] v=visitas.computeIfAbsent(ip,k->new int[3]);
        if (rota.equals("/api/analise")) return ++v[0]<=8 && ++total<=36;
        if (rota.equals("/api/estado")) return ++v[1]<=30;
        return ++v[2]<=160;
    }

    private static boolean origem(HttpServletRequest r) {
        String origem=r.getHeader("Origin");
        if (origem==null) return true;
        try {
            URI u=URI.create(origem);
            return Set.of("https","http").contains(u.getScheme())
                && u.getRawAuthority().equalsIgnoreCase(r.getHeader("Host"));
        } catch (RuntimeException ex) { return false; }
    }

    private static void rejeitar(HttpServletResponse r,int status) throws IOException {
        r.setStatus(status);
        r.setContentType("application/json;charset=UTF-8");
        r.getWriter().print(status==429?"{\"erro\":\"Limite de solicitações atingido. Aguarde um minuto.\"}":
            "{\"erro\":\"Solicitação não permitida.\"}");
    }

    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws IOException, ServletException {
        res.setHeader("Content-Security-Policy","default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'; img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
        res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("X-Frame-Options","DENY");
        res.setHeader("Referrer-Policy","no-referrer");
        res.setHeader("Permissions-Policy","camera=(), microphone=(), geolocation=()");
        String rota=req.getRequestURI();
        boolean post="POST".equals(req.getMethod()) && ROTAS.contains(rota);
        // Mesmo que o modo legado de tunel seja ativado, nunca encaminhar inferencia.
        if (tunel && Set.of("/api/analise","/api/cancelar","/api/estado").contains(rota)) {
            rejeitar(res,403); return;
        }
        if (!post && !(PUBLICO.contains(rota) && Set.of("GET","HEAD").contains(req.getMethod()))) {
            rejeitar(res,404); return;
        }
        if (rota.startsWith("/api/")) {
            res.setHeader("Cache-Control","no-store");
            String ip=req.getRemoteAddr();
            String cf=req.getHeader("CF-Connecting-IP");
            if (tunel && "127.0.0.1".equals(ip) && cf!=null && cf.matches("[a-fA-F0-9.:]{3,45}")) ip=cf;
            req.setAttribute("visitante",ip);
            if (!origem(req) || "cross-site".equals(req.getHeader("Sec-Fetch-Site"))) {
                rejeitar(res,403); return;
            }
            if (!permitir(ip,rota,System.currentTimeMillis()/60000)) { rejeitar(res,429); return; }
            if (post) {
                if (req.getContentLengthLong()<1 || req.getContentLengthLong()>6144) { rejeitar(res,413); return; }
                if (req.getContentType()==null || !req.getContentType().split(";")[0].trim().equalsIgnoreCase("application/json")) {
                    rejeitar(res,415); return;
                }
            }
        }
        chain.doFilter(req,res);
    }
}
