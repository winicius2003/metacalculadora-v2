# MetaCalculadora 2.0

[**Abrir a calculadora e testar os cenários**](https://winicius2003.github.io/metacalculadora-v2/) · [Ver a análise com IA local](docs/analise.png)

Em 2024 eu trabalhava com vendas. Quando o mês estava perto de fechar, eu queria conseguir responder a duas perguntas sem refazer as contas toda hora. Quanto faltava para a meta? Quanto mudaria no resultado se um dos indicadores melhorasse?

Foi daí que surgiu a [primeira MetaCalculadora](https://github.com/winicius2003/MetaCalculadora). Fiz uma ferramenta para mim e para os colegas que tinham a mesma dificuldade. Foi um dos projetos que me ajudaram na transição da área comercial para o desenvolvimento de software.

Hoje trabalho com engenharia de software. Resolvi voltar ao mesmo problema para mostrar como eu o resolveria agora. Mantive os poucos campos e o amarelo da primeira versão. Reescrevi o cálculo, separei a análise de desempenho e acrescentei uma forma de comparar hipóteses antes de mudar qualquer valor.

![Painel com três indicadores e a projeção do mês](docs/painel.png)

## Um teste de um minuto

A página abre com dados fictícios, sem cadastro. Clique em **Carregar exemplo** para voltar aos valores iniciais.

1. Observe os 91,65% de atingimento. O indicador B tem a maior distância ponderada até a meta.
2. Selecione **Impacto de +10%**. Nesse exemplo, melhorar A em 10% rende R$ 76,80 a mais. Em B, a mesma variação rende R$ 52,50. A prioridade muda conforme a pergunta.
3. Abra o **Simulador**. Aumentar todos os indicadores em 10% resulta em R$ 5.216,30. Aumentar apenas B em 20% resulta em R$ 5.138,00.
4. Com o modelo conectado, pergunte “Quanto falta para a meta?” ou “E se o indicador B crescer 10%?”. Abaixo da resposta ficam o motor, a duração e as ferramentas usadas.

[Comparação de cenários](docs/cenarios.png) · [Versão para celular](docs/celular.png) · [Análise com inferência local](docs/analise.png)

Esta é uma demonstração independente. Os dados, pesos e critérios de remuneração são ilustrativos. Use apenas valores fictícios.

## O cálculo

Na versão com servidor, o formulário envia o período, três indicadores com pesos que somam 100%, o valor fixo, o bônus de referência e o teto. A API refaz as contas a cada requisição. O navegador cuida da interação e da apresentação.

| Medida | Regra |
| --- | --- |
| Atingimento individual | Realizado dividido pela meta, em percentual |
| Atingimento geral | Soma de cada razão individual multiplicada pelo respectivo peso |
| Projeção | Atingimento atual multiplicado pelos dias do período e dividido pelos dias realizados |
| Bônus | Bônus de referência multiplicado pelo menor valor entre o atingimento e o teto, dividido por 100 |
| Remuneração | Fixo mais bônus arredondado aos centavos |
| Oportunidade | Maior diferença positiva entre o peso e a contribuição atual |
| Sensibilidade | Efeito de aumentar um único indicador em 10%, mantendo os demais constantes |

Uso Java 21 e BigDecimal. Preservo o numerador e o denominador da soma ponderada até a divisão final. Encontrei um caso em que arredondar um terço antes da hora fazia o sistema pedir 200,01% de crescimento para alcançar a meta. O valor correto é 200%. Esse cenário virou um teste de regressão.

A remuneração usa arredondamento comercial. O mínimo diário é arredondado para cima. Sem produção inicial, não existe percentual relativo de crescimento. Com o período encerrado, não há mínimo diário a calcular. A projeção assume ritmo constante.

## Como montei a análise

O Spring Boot 3.5.16 serve a página e as quatro rotas descritas no [contrato OpenAPI](docs/openapi.yaml). O painel usa HTML, CSS, JavaScript e Apache ECharts 6.1.0. Os arquivos são entregues pela própria aplicação, inclusive a fonte e a biblioteca dos gráficos.

O agente em Java identifica a intenção da pergunta, valida a variação informada e executa um conjunto fechado de operações. Uma análise pode consultar até seis ferramentas.

| Método | O que entrega |
| --- | --- |
| calculatePerformance | Resultado atual |
| identifyPerformanceGaps | Lacunas, ritmo diário e sensibilidade |
| calculateRequiredImprovement | Distância em pontos e variação relativa necessária |
| projectPeriodResult | Estimativa para o fechamento |
| simulateScenario | Resultado de uma hipótese |
| compareScenarios | Diferença monetária entre duas hipóteses |

O adaptador implementa ChatModel do Spring AI 1.1.8 e chama uma ponte Python autenticada. No modo híbrido o AXIOMA recebe um objetivo normalizado e um contexto temporário com os resultados. O Qwen executado pelo llama.cpp escolhe uma ação em JSON entre as opções válidas para aquele caso. A aplicação confere a estrutura e monta a resposta com os valores do cálculo.

Preferi restringir o papel do modelo. Ele pode recomendar acompanhar o ritmo diário ou concentrar esforço na maior lacuna. Uma resposta com campos extras, valores monetários ou ações desconhecidas é rejeitada. O backend orquestra as ferramentas. Não há chamada nativa de ferramentas pelo modelo nem geração livre de recomendações financeiras.

O chat usa o último cálculo como contexto. A conversa aparece no navegador e é limpa ao recalcular. Cada análise cria um contexto novo. Não há histórico compartilhado, acesso a arquivos do visitante ou comandos de sistema.

## Execução no Linux

Para a calculadora, uso JDK 21, Maven 3.9, Python 3.11 ou superior, Bash e curl. Na primeira execução o Maven baixa as dependências.

```bash
./iniciar.sh
```

Abra [127.0.0.1:8095](http://127.0.0.1:8095). Se a porta estiver ocupada, o script procura uma livre até 8115 e imprime o endereço. Para encerrar, rode `./parar.sh`.

A calculadora inicia com IA desativada. Para testar a análise sem acesso ao núcleo privado, use o modo alternativo com um Ollama local.

```bash
ollama pull qwen2.5:0.5b
IA=sim MODO=alternativo SERVICO=ollama ./iniciar.sh
```

Quem tem acesso ao AXIOMA pode usar a configuração híbrida que testei. A variável NUCLEO aponta para o diretório que contém o pacote Python axioma. O executável e o modelo ficam fora do projeto.

```bash
export NUCLEO="$HOME/privado/arapuku"
export LLAMA="$HOME/bin/llama-server"
export MODELO="$HOME/modelos/qwen.gguf"
export NOMEMODELO=qwen2.5-0.5b-instruct
export IA=sim MODO=hibrido SERVICO=llama
./iniciar.sh
./verificar.sh --completo
```

Use NOMEMODELO para identificar o arquivo realmente carregado. Testei [Qwen2.5 0.5B Instruct em GGUF](https://huggingface.co/Qwen/Qwen2.5-0.5B-Instruct-GGUF) com quantização de quatro bits, duas threads, uma requisição ativa e contexto de 1.536 tokens. O núcleo privado e os pesos são dependências externas.

O modo `MODO=experimental` exige o diretório LABORATORIO e uma validação de interpretação. O motor próprio disponível falhou nessa validação e continua bloqueado. A mudança para o modo híbrido só ocorre com `PERMITIRHIBRIDO=sim`. O modelo usado aparece na resposta. O caminho com Ollama está implementado e ainda não foi validado com um servidor real.

## Demonstração pública

A [versão pública](https://winicius2003.github.io/metacalculadora-v2/) abre diretamente no navegador. Ela usa a mesma classe Calculadora.java da API, compilada com TeaVM. Os dados ficam na aba. O painel compara cenários e informa que a IA está indisponível nessa edição. A captura de análise acima foi feita na execução local com o modelo conectado.

Em cada publicação, o GitHub Actions compara todas as propriedades dos resultados de 100 entradas sintéticas entre a JVM e o motor compilado, testa a interface e entrega somente os arquivos estáticos. Para reproduzir, rode `./verificar.sh`, depois `./demonstracao/gerar.sh` e sirva a pasta `demonstracao/target/site`.

### Demonstração temporária com a IA

O script do Cloudflare Tunnel é uma segunda opção para apresentar a integração completa. Na rede em que validei o projeto, o cliente não conseguiu resolver o endereço da Cloudflare. A demonstração com inferência foi validada localmente. Com o ambiente híbrido configurado e o cloudflared instalado, execute a partir do serviço parado.

```bash
./publicar-demo.sh
```

O script roda os testes, verifica os arquivos, sobe os serviços e faz uma consulta real. Só abre o túnel após a confirmação explícita no terminal. Confere a página, o cálculo, a análise e o bloqueio de rotas privadas antes de mostrar a URL. O computador precisa permanecer ligado e conectado. Ctrl+C encerra o túnel e os processos iniciados pelo script.

Somente o Spring Boot recebe tráfego público. A ponte e o modelo escutam na interface local. A aplicação limita as análises a oito por IP por minuto e 36 no total por minuto, com uma execução e duas posições de espera. O prazo total é de 25 segundos. As chaves são geradas em memória durante a inicialização local. Para desligar a IA e manter o painel, use `IA=nao` na inicialização. Se a ponte ou o modelo parar durante o uso, os cálculos continuam disponíveis.

## Testes e limites

`./verificar.sh` executa JUnit 5, Mockito, os testes Python e as verificações estáticas. Com a aplicação em execução também confere as rotas HTTP. O GitHub Actions repete a suíte pública sem acessar o núcleo privado.

| Verificação local | Resultado |
| --- | --- |
| Java | 19 testes aprovados de cálculo, API, validação, limite, fila e cancelamento |
| Python | 4 testes de contrato, isolamento e autorização de contingência |
| Chromium | Dez larguras entre 320 e 1.440 px, gráficos, edição, simulação e chat |
| AXIOMA com Qwen e llama.cpp | Cinco perguntas reais com resultados conferidos contra o cálculo |
| Qwen direto pelo llama.cpp | As mesmas cinco consultas passaram no modo alternativo, com mediana de 979 ms |
| Queda do modelo | Análise indisponível e cálculo preservado |
| Docker Compose | Configurações validadas. Imagens ainda sem execução nesta máquina |

Na segunda rodada de cinco consultas locais no modo híbrido, a mediana foi de 1,475 s, com mínimo de 1,265 s e máximo de 1,726 s. Os picos de memória residente observados foram de 631 MiB para o modelo, 196 MiB para a JVM e 19 MiB para a ponte. Durante a inferência, o modelo ocupou em média 1,91 núcleo. A máquina de teste tinha processador AMD EPYC. A amostra é pequena e o desempenho no Intel Core i5-4200U precisa ser medido no próprio computador.

Para repetir a medição, rode `./verificar.sh --completo` com um modelo ativo. Para repetir o teste visual, instale Playwright e Chromium e execute `python3 testes/interface.py`. Essa rotina atualiza as capturas na pasta docs. As respostas simuladas com Mockito servem para testar falhas e contratos. As medições acima usam inferência real.

## Contêineres

`docker compose up --build` inicia a calculadora sem IA. O perfil opcional `ia` inclui a ponte e o Ollama. Os três serviços dividem a rede do contêiner web. Somente a porta do Spring Boot é publicada em loopback.

```bash
export NUCLEO="$HOME/privado/arapuku"
export CHAVE=$(openssl rand -hex 32)
export MODO=hibrido IA=sim NOMEMODELO=qwen2.5:0.5b
docker compose --profile ia up --build -d
docker compose --profile ia exec ollama ollama pull qwen2.5:0.5b
```

Para uma instalação permanente, mantenha o núcleo privado em volume somente para leitura, use um gerenciador de segredos e direcione o proxy HTTPS apenas ao serviço web. A fila e as cotas são locais a cada processo. Várias réplicas exigem controle compartilhado.

João Winícius de Oliveira Souza
