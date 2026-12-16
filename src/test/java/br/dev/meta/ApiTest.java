package br.dev.meta;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"IA=nao"})
@AutoConfigureMockMvc
class ApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    String corpo;
    @BeforeEach void dados() throws Exception { corpo=json.writeValueAsString(CalculadoraTest.exemplo()); }
    @Test void calcula() throws Exception {
        mvc.perform(post("/api/calculo").contentType("application/json").content(corpo))
            .andExpect(status().isOk()).andExpect(jsonPath("$.atual.remuneracao").value(5033))
            .andExpect(header().string("Cache-Control","no-store"));
    }
    @Test void raizProtegida() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(header().exists("Content-Security-Policy"))
           .andExpect(header().string("X-Frame-Options","DENY"));
        for(String path:List.of("/actuator","/.env","/servidor.py","/v1/models","/error","/openapi","/pom.xml","/api/calculo"))
            mvc.perform(get(path)).andExpect(status().isNotFound());
    }
    @Test void recusaCorposInvalidos() throws Exception {
        for(String invalido:List.of("{}","[]",corpo.replace("\"dias\":21","\"dias\":0"),
                corpo.replace("\"dias\":21","\"dias\":21.9"),corpo.replace("\"dias\":21","\"dias\":\"3\""),
                corpo.replace("\"peso\":40","\"peso\":41"),corpo.replace("\"meta\":1000","\"meta\":0"),
                corpo.replace("\"atual\":960","\"atual\":-1"),corpo.replace("\"dias\":21","\"dias\":2,\"dias\":5"),
                corpo.replace("\"bonus\":2000","\"bonus\":1.002"),corpo+"{}",corpo.replace("\"dias\"","\"arquivo\"")))
            mvc.perform(post("/api/calculo").contentType("application/json").content(invalido))
                .andExpect(status().isBadRequest());
    }
    @Test void bloqueiaOrigemExternaEConteudoInvalido() throws Exception {
        mvc.perform(post("/api/calculo").header("Host","localhost").header("Origin","https://example.org")
            .contentType("application/json").content(corpo)).andExpect(status().isForbidden());
        mvc.perform(post("/api/calculo").contentType("text/plain").content(corpo)).andExpect(status().isUnsupportedMediaType());
        mvc.perform(post("/api/calculo").contentType("application/json").content("x".repeat(7000)))
            .andExpect(status().isPayloadTooLarge());
    }
    @Test void semModelo() throws Exception {
        mvc.perform(get("/api/estado")).andExpect(jsonPath("$.disponivel").value(false));
        String p=json.writeValueAsString(new Agente.Pedido(UUID.randomUUID(),"Quanto falta?",CalculadoraTest.exemplo()));
        mvc.perform(post("/api/analise").contentType("application/json").content(p)).andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/analise").contentType("application/json").content(p.replace("Quanto falta?","<script>")))
            .andExpect(status().isBadRequest());
    }
    @Test void tunelNaoExpoeInferencia() throws Exception {
        var filtro=new Protecao("sim");
        for(String rota:List.of("/api/analise","/api/cancelar","/api/estado")) {
            var req=new org.springframework.mock.web.MockHttpServletRequest("POST",rota);
            var res=new org.springframework.mock.web.MockHttpServletResponse();
            filtro.doFilter(req,res,(a,b)->{throw new AssertionError("Rota privada encaminhada");});
            assertThat(res.getStatus()).isEqualTo(403);
        }
    }
    @Test void limitePorVisitanteEMinuto() {
        var filtro=new Protecao("nao");
        for(int i=0;i<8;i++) assertThat(filtro.permitir("um","/api/analise",1)).isTrue();
        assertThat(filtro.permitir("um","/api/analise",1)).isFalse();
        assertThat(filtro.permitir("dois","/api/analise",1)).isTrue();
        assertThat(filtro.permitir("um","/api/calculo",1)).isTrue();
        assertThat(filtro.permitir("um","/api/analise",2)).isTrue();
    }
}
