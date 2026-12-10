# ClinicalStudyPB · App do participante (Expo)

Aplicativo mobile (Expo SDK 58, Expo Router) do participante: login, meus estudos e visitas. Só o perfil **Participante** entra; os demais perfis usam a aplicação web. Todos os dados são fictícios.

## Variáveis de ambiente

Copie `.env.example` para `.env.local` (ignorado pelo Git) e ajuste.

| Variável | Para que serve | Padrão |
|---|---|---|
| `EXPO_PUBLIC_API_URL` | URL do backend | `http://localhost:8081` |
| `EXPO_PUBLIC_USE_MOCKS` | `true` troca a API por respostas em memória (`src/api/mocks/`) | desligado |
| `EXPO_PUBLIC_MOCK_ERRO` | `true`, junto dos mocks, faz `/api/me/*` responder 500 para exercitar o estado de erro | desligado |

Onde o app roda define a URL da API:

| Onde o app roda | `EXPO_PUBLIC_API_URL` |
|---|---|
| Navegador (`npm run web`) ou simulador iOS | `http://localhost:8081` |
| Emulador Android | `http://10.0.2.2:8081` |
| Celular físico (Expo Go) | `http://<IP-da-máquina>:8081`, com celular e computador na mesma rede Wi-Fi |

## Como rodar

```bash
npm ci
```

**Com o backend** (dados de demonstração, perfil `demo`). Na raiz do repositório, suba o ambiente (`docker compose up -d db backend`, que já usa o perfil `demo`) ou rode o backend local com `SPRING_PROFILES_ACTIVE=demo` (veja `docs/tutorial-inicializacao.md`). Depois:

```bash
npm start          # Expo na porta 8082 (a para web: npm run web)
```

**Com mocks** (sem backend, para desenvolver telas e testar estados de erro):

```bash
# PowerShell
$env:EXPO_PUBLIC_USE_MOCKS="true"; npm start
# Bash
EXPO_PUBLIC_USE_MOCKS=true npm start
```

Os mocks existem para desenvolvimento e testes de componente. **A entrega roda contra a API real.**

### Participante de demonstração

| E-mail | Senha |
|---|---|
| `participante@clinicalstudy.test` | `senha-de-teste` |

## Comandos

| Comando | O que faz |
|---|---|
| `npm run lint` | ESLint |
| `npm run typecheck` | TypeScript sem emitir arquivos |
| `npm test` | Jest (preset `jest-expo`) e Testing Library; roda também no job **Mobile** do CI |
| `npm run api:tipos` | Gera `src/api/schema.d.ts` (Sprint 2), `src/api/schema-sprint3.d.ts` (Sprint 3) e `src/api/schema-sprint4.d.ts` (Sprint 4) a partir de `docs/api/*.yaml`; rode de novo quando o contrato mudar |

## E2E com Maestro

Fluxos de ponta a ponta do app, com o [Maestro](https://maestro.mobile.dev), em `.maestro/`. O fluxo consolidado T159 roda contra a API real (sem mocks) no workflow manual ou em pushes para `main`.

| Fluxo | O que faz |
|---|---|
| `.maestro/fluxo-participante.yaml` | Login com `participante@clinicalstudy.test`, aba **Estudos**, detalhe do estudo "Demo - Acompanhamento de participantes", aba **Visitas** (próximas, detalhe da visita e histórico com o resumo "comparecimento: 1 de 1 visitas") e **Sair** pelo Perfil (volta ao login) |
| `.maestro/fluxo-visitas.yaml` | (T121, opcional) só as visitas: próximas, detalhe e histórico com o resumo |
| `.maestro/login-perfil-recusado.yaml` | Login com `coordenador@clinicalstudy.test`: mensagem "exclusivo para participantes", sem abrir as abas |
| `.maestro/fluxo-solicitacoes.yaml` | (T128, legado) Fluxo anterior de RF19 que tenta confirmar Retorno A e pedir reagendamento de Retorno B. Esses estados já vêm semeados pela T157; não execute esse fluxo contra o banco demo consolidado. Use `.maestro/e2e-release2.yaml` para a Release 2. |
| `.maestro/e2e-release2.yaml` | (T159) Fluxo integrado RF17–RF20 com o usuário T157 `demo.solicitante@clinicalstudy.test`: consulta estudo, próximas visitas e histórico; verifica a presença confirmada e o reagendamento pendente sem mutar esses estados; solicita retirada. A solicitação de retirada altera os dados, então use um banco demo recém-criado em cada execução. Em CI, PostgreSQL é novo por workflow. Gera capturas RF17–RF20 e relatório JUnit. |

Os fluxos começam com `launchApp: clearState` e usam texto visível e `testID`, nunca coordenadas. O cenário consolidado compila como APK autossuficiente e permite HTTP para acessar o backend demo no emulador Android.

**Pré-requisitos locais:** Java 17+, Android Studio com um AVD (Android 13+), Node/npm e o Maestro CLI (`maestro --version`). Instalação do Maestro: <https://docs.maestro.dev/getting-started/installing-maestro> (no Windows, siga a seção do Windows ou use o WSL).

**Passo a passo:**

1. Inicie um PostgreSQL vazio e o backend com perfil `demo` (na raiz: `docker compose up -d db backend`, ou `SPRING_PROFILES_ACTIVE=demo`); a migration T157 cria os dados de demonstração.
2. Neste diretório, instale as dependências, gere o APK e execute o fluxo no emulador:
   ```bash
   npm ci
   npx expo prebuild --platform android --non-interactive
   # Bash
   (cd android && ./gradlew assembleRelease --no-daemon)
   adb install -r android/app/build/outputs/apk/release/app-release.apk
   maestro test --format junit --output maestro-results.xml .maestro/e2e-release2.yaml
   ```
   Em PowerShell, substitua o passo Gradle e o caminho do APK por:
   ```powershell
   Push-Location android
   .\gradlew.bat assembleRelease --no-daemon
   Pop-Location
   adb install -r android\app\build\outputs\apk\release\app-release.apk
   ```
3. Como o RF20 cria uma retirada pendente, recrie o banco demo antes de repetir o fluxo. No CI, cada execução usa um PostgreSQL novo.
4. Para executar os fluxos legados que ainda usam Expo Go:
   ```bash
   # PowerShell
   $env:EXPO_PUBLIC_API_URL="http://10.0.2.2:8081"; npm start
   # Bash
   EXPO_PUBLIC_API_URL=http://10.0.2.2:8081 npm start
   ```
   Em outro terminal:
   ```bash
   maestro test .maestro/fluxo-participante.yaml
   maestro test .maestro/login-perfil-recusado.yaml
   ```
5. As capturas (`takeScreenshot`) caem no diretório de execução do Maestro.

Para inspecionar a tela e achar identificadores: `maestro studio`. A evidência de cada execução fica em [`docs/sprint3/e2e-mobile-evidencia.md`](../../docs/sprint3/e2e-mobile-evidencia.md).

## Estrutura

```
src/
├── api/
│   ├── cliente.ts        # fetch único: token, timeout de 15 s, 401 central (definirAoExpirarSessao)
│   ├── erro.ts           # ErroApi (status, codigo, errosCampo) e mensagemDoErro()
│   ├── mocks/            # respostas em memória (EXPO_PUBLIC_USE_MOCKS)
│   └── schema*.d.ts      # tipos gerados do contrato OpenAPI
├── app/                  # rotas (Expo Router): login, (tabs), estudos/[estudoId], visitas/[visitaId]
├── components/           # Tela, Cartao, Botao, Selo, EstadoVazio, EstadoErro, Carregando e o tema
└── contexts/sessao.tsx   # sessão (SecureStore); um 401 fora do login limpa o token e volta ao login
```

## Erros da API

O cliente entende o formato único de erro da Sprint 2 (`status`, `codigoRegra`, `mensagem`, `errosCampo[{campo, erro}]`). Nas telas, use `mensagemDoErro(erro)` para exibir a mensagem. Falha de rede vira `ErroApi` com `codigo: 'SEM_CONEXAO'`.
