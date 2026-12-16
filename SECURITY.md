# Seguranca

## Escopo

A demonstracao publica e exclusivamente estatica. Ela nao oferece inferencia, API de IA, credenciais, persistencia ou acesso ao nucleo privado. Use dados ficticios. A instalacao com inferencia deve permanecer em ambiente local, sem tunel ou proxy publico.

## Relato de vulnerabilidades

Nao publique credenciais, dados pessoais ou provas que contenham informacoes privadas em issues. Use a opcao de relato privado de vulnerabilidade na aba Security, quando habilitada. Caso contrario, solicite um canal privado sem incluir detalhes sensiveis na issue.

## Resposta a incidentes

Revogue e rotacione imediatamente qualquer segredo exposto. Investigue o historico, artefatos e logs. Remover um arquivo do ultimo commit nao remove copias anteriores, forks ou caches. Reescrita de historico requer revisao e autorizacao especifica.

## Controles

A publicacao passa por testes e verificacao da lista de arquivos estaticos. O pipeline tambem inclui verificacoes de segredos, dependencias e analise estatica. O resultado de cada execucao pode ser consultado na aba Actions. Esses controles reduzem riscos; nao certificam ausencia de vulnerabilidades.
