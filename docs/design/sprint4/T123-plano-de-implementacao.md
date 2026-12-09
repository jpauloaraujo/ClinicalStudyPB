# T123 · Plano de implementação: contrato OpenAPI do RF19 no app

> **Sprint 4** · PBI-26 · RF19 · **Estimativa:** 2h · **Prazo no planejamento:** Ter 24/11/2026
> **Plano escrito em:** 30/11/2026 · **Situação:** ✅ implementado e verificado localmente em 30/11; faltam commit, PR e CI
> **Execução, falhas, diferenças em relação ao plano e pendências:** [registro de testes da T123](../../testes/testes-t123-contrato-openapi-rf19.md)
> **Fontes:** [documento da task](T123-contrato-openapi-do-rf19-no-app.md), [convenções da Sprint 4](00-convencoes-e-contrato-compartilhado.md), [T125](T125-endpoints-me-do-rf19-e-swagger.md) e o código de `origin/develop` (commit `b3cad0f`).

## 1. Escopo

**Entra:** `openapi-sprint4.yaml` com 3 operações, apoio reutilizável de teste de contrato, `ContratoOpenApiSprint4Test`, ajuste do regex da Sprint 3, scripts `api:tipos` e tipos gerados.

**Não entra:** controller, record, serviço, migration, mudança no `openapi-sprint3.yaml` (seção 7), refatoração dos testes das Sprints 2 e 3, caminhos dos PBIs 27 a 31.

**Dependência:** o documento declara a T122, mas nada daqui usa código dela. As duas podem andar em paralelo, sem arquivos em comum.

## 2. Objetivo de extensibilidade

Os PBIs 27 a 30 acrescentam 11 operações a este contrato (contagem acumulada: 3, 7, 9, 11 e 14). Meta: **acrescentar uma operação exige o YAML e uma entrada no catálogo do teste**, sem copiar método de teste e sem desligar conferência de operação já publicada.

| Ponto de variação | Quem estende | Como fica preparado |
|---|---|---|
| Operação nova | T129, T131, T136 a T138, T143, T145, T150, T153 | Catálogo de operações (4.3) |
| Contrato antes do endpoint | Todo PBI | Marca `pendenteAte` por operação, no lugar de desligar o teste inteiro |
| `SolicitacaoResponse` da web | T129 | Schema `SolicitacaoBase`, composto com `allOf` |
| Pedido de retirada | T136, T137 | Enums nomeados; campos de visita já anuláveis |
| Schema comparado com record | T125 em diante | Leitura de campos que entende `allOf` e `$ref` |
| Contrato de outra sprint | Release 3 | `support/ContratoOpenApi` recebe o caminho do YAML |

**Limite proposital:** não entram gerador de YAML, classe-base abstrata de teste nem script que descubra arquivos para o `api:tipos`. Cada sprint acrescenta uma linha ao script, e os PBIs não mexem nele.

## 3. Pré-condições e estado de partida

| # | Item | Estado em 30/11 |
|---|---|---|
| E1 | Documentos da Sprint 4 na base | Estão em `origin/develop`. A `main` local não tem a pasta |
| E2 | Branch | A fazer, a partir de `origin/develop`: `feat/task123-contrato-openapi-rf19-app`. O checkout atual é a branch da T122; não levar arquivos dela nem os não rastreados |
| E3 | `docs/api/openapi-sprint4.yaml` | Não existe |
| E4 | Schema de erro | No YAML chama-se **`Erro`**. O record Java é `ErroResponse`, com `@Schema(name = "Erro")` |
| E5 | Testes de contrato | Cada um repete a leitura do YAML e de `/v3/api-docs` em métodos privados |
| E6 | CI | Não confere se os `schema-*.d.ts` correspondem aos YAML |

Nenhum teste nem geração de tipos foi executado na elaboração deste plano.

## 4. Desenho

### 4.1 `openapi-sprint4.yaml`

- `openapi: 3.0.3`, mesmo `servers`, `security` e `bearerAuth` da Sprint 3; tag `Participante (me)`.
- `components.parameters.VisitaAgendadaId` e `components.responses.Erro400`, `Erro401`, `Erro403`, `Erro404`, `Erro409`, com os mesmos nomes da Sprint 3.
- `components.schemas.Erro`: cópia exata do da Sprint 3. Um teste compara os dois e acusa divergência. O RQ-01 diz `ErroResponse`; usar `Erro`, que é o nome no YAML e no Swagger (E4).
- `MinhaVisitaResponse`: **sem cópia**, por `$ref: './openapi-sprint3.yaml#/components/schemas/MinhaVisitaResponse'`. Os campos que a T125 acrescentar passam a valer nos dois contratos.

Schemas do pedido:

```yaml
TipoSolicitacao:      { type: string, enum: [REAGENDAMENTO, RETIRADA] }
SituacaoSolicitacao:  { type: string, enum: [PENDENTE, ATENDIDA, RECUSADA] }

PedidoReagendamentoRequest:
  type: object
  required: [motivo]
  properties:
    motivo:        { type: string, minLength: 5, maxLength: 500 }
    dataPreferida: { type: string, format: date, nullable: true }

# Campos que o app e a web (T129) têm em comum
SolicitacaoBase:
  type: object
  required: [id, tipo, estudoId, situacao, criadoEm]
  properties:
    id, tipo, estudoId, visitaAgendadaId, visitaNome, dataHoraVisita,
    motivo, dataPreferida, situacao, resposta, criadoEm, respondidoEm

MinhaSolicitacaoResponse:
  allOf:
    - $ref: '#/components/schemas/SolicitacaoBase'
    - type: object
      required: [estudoTitulo]
      properties:
        estudoTitulo: { type: string }
```

O bloco de `SolicitacaoBase` está abreviado; no arquivo, cada propriedade leva tipo, formato e descrição. São anuláveis: `visitaAgendadaId`, `visitaNome`, `dataHoraVisita` (nulos na retirada), `motivo`, `dataPreferida`, `resposta` e `respondidoEm`. O `minLength: 5` vale após `trim`, o que a descrição precisa dizer.

Operações:

| Operação | `operationId` | Corpo | Sucesso | Erros |
|---|---|---|---|---|
| `POST /api/me/visitas/{visitaAgendadaId}/confirmacao` | `confirmarPresenca` | nenhum | 200 `MinhaVisitaResponse` | 401, 403, 404, 409 |
| `POST /api/me/visitas/{visitaAgendadaId}/pedidos-reagendamento` | `pedirReagendamento` | `PedidoReagendamentoRequest` | 201 `MinhaSolicitacaoResponse` | 400, 401, 403, 404, 409 |
| `GET /api/me/pedidos` | `meusPedidos` | nenhum | 200 lista de `MinhaSolicitacaoResponse`, mais recentes primeiro | 401, 403 |

### 4.2 Códigos de erro na descrição (RQ-06)

Cada código aparece entre crases, na ordem de verificação, o que permite ao teste conferir a ordem sem confundir `RETIRADA_PENDENTE` com `PEDIDO_RETIRADA_PENDENTE` (PBI-28).

- **Confirmar:** 404, depois `VISITA_NAO_ESTA_AGENDADA`, `VISITA_JA_OCORREU`, `ESTUDO_FORA_DE_RECRUTAMENTO_OU_EXECUCAO`, `PARTICIPANTE_RETIRADO`, `RETIRADA_PENDENTE`, `PRESENCA_JA_CONFIRMADA`.
- **Pedir reagendamento:** 404, os cinco primeiros códigos acima, depois `PEDIDO_REAGENDAMENTO_PENDENTE`, `MOTIVO_OBRIGATORIO`, `DATA_PREFERIDA_NO_PASSADO`.

Na segunda operação, descrever também que o corpo malformado ou com motivo acima de 500 caracteres responde 400 **antes** dessa sequência, porque o `@Valid` da T125 roda antes do serviço. Motivo ausente ou curto segue a sequência (`MOTIVO_OBRIGATORIO`, RQ-T125-04), apesar do `required` no schema.

Cada resposta de erro leva um exemplo de corpo. Onde o exemplo difere do genérico, declarar `content` na própria operação. Dados fictícios, com ids no padrão `d7300000-0000-4000-8000-00000000PPNN`.

### 4.3 Testes de contrato

**`support/ContratoOpenApi.java` (novo):** classe comum, sem Spring, usada por composição.

| Método | Faz |
|---|---|
| `ContratoOpenApi(Path yaml)` | Carrega o documento uma vez |
| `operacoes()` | Conjunto `"POST /api/..."` |
| `operacao(assinatura)` | Mapa da operação |
| `respostas(assinatura)` | Códigos HTTP declarados |
| `schema(nome)` | Mapa do schema |
| `campos(nome)` e `obrigatorios(nome)` | Somam `properties` e `required`, seguindo `allOf` e `$ref` local ou externo |
| `referenciasQuebradas()` | Todo `$ref` que não resolve |
| `static operacoesDaApi(MockMvc)` | Lê `/v3/api-docs` |

**`ContratoOpenApiSprint4Test`:** as expectativas ficam em um catálogo, e os métodos percorrem o catálogo.

```java
/** @param pendenteAte task que publica o endpoint; null quando a API já o publica. */
record Operacao(String assinatura, Set<String> respostas, List<String> codigosNaOrdem, String pendenteAte) {}

private static final List<Operacao> CATALOGO = List.of(
        // PBI-26 (T123)
        new Operacao("POST /api/me/visitas/{visitaAgendadaId}/confirmacao",
                Set.of("200", "401", "403", "404", "409"), CODIGOS_CONFIRMACAO, "T125"),
        new Operacao("POST /api/me/visitas/{visitaAgendadaId}/pedidos-reagendamento",
                Set.of("201", "400", "401", "403", "404", "409"), CODIGOS_REAGENDAMENTO, "T125"),
        new Operacao("GET /api/me/pedidos",
                Set.of("200", "401", "403"), List.of(), "T125"));
```

A contagem exigida pelas convenções passa a ser o tamanho do catálogo: o teste compara o **conjunto exato** de operações, o que é mais forte que conferir só o número. O regex é o da seção 2 das convenções, copiado sem mudança, e já cobre os 14 caminhos da sprint.

| CT | Teste | RQ |
|---|---|---|
| CT-01 | O YAML tem exatamente as operações do catálogo | 01, 02, 03, 04, 09 |
| CT-02 | Todo caminho do YAML casa com o regex da Sprint 4 e não casa com o da Sprint 3 | 08, 09 |
| CT-03 | Cada operação declara exatamente as respostas do catálogo (todas com 401 e 403) | 02, 03, 04, 09 |
| CT-04 | Códigos na descrição, na ordem do catálogo; cada resposta de erro tem exemplo | 06 |
| CT-05 | Nenhum `$ref` quebrado, inclusive o externo | 01, 02 |
| CT-06 | `Erro` igual ao da Sprint 3 | 01 |
| CT-07 | `PedidoReagendamentoRequest`: `required`, `minLength`, `maxLength`, `format`; `MinhaSolicitacaoResponse`: campos e obrigatórios somados do `allOf`; os dois com exemplo | 05 |
| CT-08 | Confirmação sem `requestBody`; nenhuma operação com `participanteId`, `participacaoId` ou `usuarioId` | 02, 04 |
| CT-09 | Todo endpoint da Sprint 4 publicado pela API está no YAML | 09 |
| CT-10 | `@Disabled("T125")`: o que não está pendente existe na API | 09 |
| CT-11 | O que está marcado como pendente **ainda não** existe na API | Extensibilidade |

O CT-09 passa sem comparar nada enquanto não houver endpoint. O CT-11 é a trava: quando a T125 publicar os endpoints, ele falha até a marca `pendenteAte` ser retirada, então ela não fica esquecida. Depois da T125, um contrato novo entra como pendente e o CT-10 continua valendo para o que já foi publicado.

**Sprint 3:** só o trecho `me/.*` muda, para `me/(estudos(/\{estudoId})?|visitas/(proximas|historico))`, com a barra invertida duplicada na string Java.

**Fora da T123:** comparar schemas com records e enums com enums Java. Os records são da T125 e os enums, da T122; exigir isso agora criaria a dependência que hoje não existe.

### 4.4 Tipos gerados

Acrescentar aos dois `package.json`, no fim de `api:tipos`:

```
&& npx --yes openapi-typescript@7.13.0 ../../docs/api/openapi-sprint4.yaml -o src/api/schema-sprint4.d.ts
```

Atualizar a linha do `api:tipos` no `mobile/ClinicalStudyPB/README.md`. Não criar apelidos de tipo (`api/solicitacoes.ts` é da T126 no app e de tasks posteriores na web).

## 5. Passos

| Passo | Conteúdo | Tempo |
|---|---|---|
| P0 | Criar a branch; rodar `.\mvnw.cmd test -Dtest="ContratoOpenApi*Test"` como linha de base. Prova rápida do `$ref` externo: gerar tipos de um YAML mínimo no scratchpad que aponte para o schema da Sprint 3 | 20 min |
| P1 | Regex da Sprint 3 e conferência de que o teste continua verde | 5 min |
| P2 | `support/ContratoOpenApi` | 25 min |
| P3 | `ContratoOpenApiSprint4Test` (vermelho, sem o YAML) | 25 min |
| P4 | `openapi-sprint4.yaml` até o teste ficar verde | 40 min |
| P5 | `api:tipos`, geração nos dois projetos e README do app | 15 min |
| P6 | Verificação (seção 8) e PR para a `develop` | 20 min |

Total de cerca de 2h30, contra 2h estimadas; a diferença é o apoio reutilizável (P2). Se o prazo apertar, cortar nesta ordem: CT-06, depois `referenciasQuebradas` para os `$ref` locais (manter o externo). Catálogo e CT-11 ficam.

**Plano B do P0:** se o `$ref` externo não gerar tipos utilizáveis, copiar `MinhaVisitaResponse` e `SituacaoVisita` para o YAML da Sprint 4 e acrescentar um teste de igualdade entre as cópias. A T125 passa a alterar os dois arquivos. Registrar a troca no PR.

## 6. Como um PBI seguinte estende o contrato

1. Acrescentar no YAML só os caminhos e schemas da própria fatia, reutilizando `Erro`, as respostas e os enums.
2. Acrescentar uma entrada no `CATALOGO`, com `pendenteAte` igual à task do endpoint.
3. Na task do endpoint, trocar `pendenteAte` para `null` (o CT-11 cobra) e comparar os schemas novos com os records usando `campos(nome)`.
4. Rodar `npm run api:tipos` nos dois projetos.

Exemplo (T129): `SolicitacaoResponse` é um `allOf` de `SolicitacaoBase` com `participacaoId`, `participanteCodigo`, `participanteNome`, `dataHoraAtual`, `janelaInicio`, `janelaFim` e `respondidoPor`, sem `estudoTitulo`. O regex não muda.

Registrar este roteiro no Javadoc do teste e na nota de bastão do PBI-26 (T128).

## 7. O que passa para a T125

| # | Item | Motivo |
|---|---|---|
| H1 | Campos novos de `MinhaVisitaResponse` no `openapi-sprint3.yaml` (RQ-T123-07) | Antes do record, `schemaMeVisitasTemOsCamposDoDto` falha. A tabela da seção 3 do documento da T123 lista o arquivo, mas o RQ-07 manda entregar junto com a T125 |
| H2 | Atualizar `schemasDasVisitasDoParticipante` | Usa `containsExactly` nos 10 campos atuais, e a lista de arquivos da T125 não cita `ContratoOpenApiSprint3Test` |
| H3 | Remover o `@Disabled` e os três `pendenteAte` | RQ-T125-11 e CT-11 |
| H4 | Comparar `PedidoReagendamentoRequest` e `MinhaSolicitacaoResponse` com os records, e os dois enums com os do Java | Só então existem os dois lados |
| H5 | Regenerar `schema-sprint3.d.ts` **e** `schema-sprint4.d.ts` | O segundo incorpora `MinhaVisitaResponse` pelo `$ref` |

H1, H2 e H4 não estão escritos assim no documento da T125. Colar esta tabela no PR da T123.

## 8. Verificação, critérios de aceite e rastreabilidade

1. `.\mvnw.cmd test -Dtest="ContratoOpenApi*Test"`: três contratos verdes, com um teste ignorado (CT-10).
2. `.\mvnw.cmd verify "-Djacoco.haltOnFailure=true"`.
3. `npm run api:tipos` nos dois projetos; conferir com `git diff` que `schema.d.ts` e `schema-sprint3.d.ts` não mudaram. Rodar de novo e confirmar que nada muda.
4. App: `npm run lint`, `npm run typecheck`, `npm test`. Web: `npm run lint`, `npm test`, `npm run build`.
5. Conferir que `schema-sprint4.d.ts` é igual nos dois projetos.

O `npx` baixa o `openapi-typescript` na primeira execução, então o passo 3 precisa de rede.

| Critério de aceite | Evidência |
|---|---|
| O YAML descreve as três operações com os códigos de erro | CT-01, CT-03, CT-04 |
| Os tipos gerados compilam na web e no app | Passos 3 e 4 |
| Os testes de contrato das três sprints passam | Passos 1 e 2 e CI |

| RQ | Passo | Arquivo | Testes | Estado |
|---|---|---|---|---|
| RQ-T123-01 a 05 | P4 | `docs/api/openapi-sprint4.yaml` | CT-01, 03, 05 a 08 | ✅ |
| RQ-T123-06 | P4 | idem | CT-04 | ✅ |
| RQ-T123-07 | nenhum | Passa para a T125 (H1) | Teste da Sprint 3 continua verde | ➡️ T125 |
| RQ-T123-08 | P1 | `ContratoOpenApiSprint3Test.java` | CT-02 e a suíte da Sprint 3 | ✅ |
| RQ-T123-09 | P2, P3 | `support/ContratoOpenApi.java`, `ContratoOpenApiSprint4Test.java` | CT-01 a CT-11 | ✅ |
| RQ-T123-10 | P5 | Dois `package.json` e dois `schema-sprint4.d.ts` | Passos 3 e 4 | ✅ |

Rastro: `@DisplayName` começa com `T123 RQ-NN` (o CT-11, que não vem de um RQ, começa com `T123`); commits `feat(T123): ...` e `test(T123): ...`; revisão por I4. Falhas são registradas como `D-T123-NN` em `docs/testes/testes-t123-contrato-openapi-rf19.md` **antes** da correção. O registro geral de defeitos recebe esses itens em uma branch de documentação, nunca na branch da task.

## 9. Riscos

| ID | Risco | Mitigação |
|---|---|---|
| R1 | O `$ref` externo falha no gerador ou gera um tipo diferente do da Sprint 3 | Prova no P0 e plano B |
| R2 | Mudança no schema da Sprint 3 altera o contrato da Sprint 4 sem ninguém notar | É o efeito desejado; H5 e a revisão do diff gerado |
| R3 | O CI não confere os tipos gerados (E6) | Passo 3; um job de conferência é assunto de outra task |
| R4 | Contrato e implementação divergem até a T125 | CT-11, H3 e H4 |
| R5 | Prazo de 24/11 vencido e PBIs seguintes à espera | PR pequeno, só de contrato, sem aguardar a T122 |

## 10. Decisões para a revisão do PR

| # | Decisão | Alternativa descartada |
|---|---|---|
| D1 | Schema de erro chamado `Erro` | `ErroResponse`, como diz o RQ-01: criaria um segundo nome para o mesmo formato |
| D2 | `$ref` externo para `MinhaVisitaResponse` | Cópia no YAML da Sprint 4 (fica como plano B) |
| D3 | `SolicitacaoBase` com `allOf` já na T123 | Esquema único agora e separação na T129, mexendo em contrato já publicado |
| D4 | Apoio de teste usado só pela Sprint 4 | Migrar os testes das Sprints 2 e 3: aumenta o PR sem requisito |
| D5 | `pendenteAte` e CT-11, mantendo o `@Disabled("T125")` do RQ-09 | Só o `@Disabled`: o próximo contrato antecipado desligaria a conferência inteira |
| D6 | Uma linha por sprint no `api:tipos` | Script que descobre os YAML: código extra em dois projetos para uma mudança rara |

## 11. Definition of Done

- [ ] RQ-01 a RQ-06 e RQ-08 a RQ-10 atendidos; RQ-07 registrado para a T125
- [ ] Contratos das três sprints verdes e CI verde
- [ ] Tipos gerados sem edição manual
- [ ] Tabela da seção 7 no PR
- [ ] Falhas registradas antes de corrigidas
- [ ] PR para a `develop`, revisado por I4
- [ ] RF01 a RF18 sem regressão
