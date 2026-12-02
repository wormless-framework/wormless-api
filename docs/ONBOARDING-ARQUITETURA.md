# Guia de arquitetura e fluxo — Wormless API

Este documento descreve o código presente no repositório para orientar quem está chegando ao projeto. Foi elaborado a partir de `src/main/java`, configurações, `action.yml`, `Dockerfile`, `docker-compose.yml` e `README.md`. O projeto é uma API Spring Boot; onde um componente existe mas não é chamado pelo fluxo principal, isso é indicado explicitamente.

## 1. Visão geral e arquitetura

### Stack e execução

- Java 21, Spring Boot 4.1.1, Maven.
- Spring MVC para HTTP, Spring Security para autenticação/autorização e Spring Data JPA/Hibernate para persistência.
- MySQL 8; schema atualizado por `spring.jpa.hibernate.ddl-auto=update`.
- OpenFeign para o cliente HTTP do Gemini.
- JGit para clonar repositórios em operações de triagem e deep scan.
- Docker Compose sobe MySQL e API. O container da API é construído em duas etapas e executa como usuário não-root.
- CI usa Maven, Checkstyle, SpotBugs, JaCoCo e testes com Testcontainers (ver `.github/workflows`).

### Estilo arquitetural

É um **monólito em camadas**, com um pacote por camada:

```text
HTTP (controller)
        ↓
Serviços (services)  ──→ clientes externos (GeminiCliente/Feign, JGit)
        ↓
Repositórios Spring Data JPA (repository)
        ↓
Entidades JPA / MySQL (entities)
```

A regra é que cada camada só fale com a camada imediatamente abaixo: nenhum controller injeta repositório. Os pacotes de apoio são `dto` (contratos HTTP), `exception` (exceções e `GlobalExceptionHandler`) e `config` (segurança, filtro JWT e carga inicial). O subpacote `services/analise` contém o motor de análise estática, com resultado e contexto próprios, desacoplado da persistência. Não há evidência de arquitetura distribuída nem de mensageria: a análise de upload é executada no próprio request, apesar de `@EnableAsync` estar habilitado na aplicação.

### Padrões identificáveis

- **Controller–Service–Repository**: controllers delegam casos de uso a services; services encapsulam regras e usam repositories.
- **Dependency Injection / IoC**: beans Spring são montados por construtor; Lombok `@RequiredArgsConstructor` reduz boilerplate.
- **Repository**: interfaces Spring Data encapsulam consultas JPA.
- **Template Method + composição (esteira de analisadores, hook 1)**: `TesteSeguranca` define o contrato e `TesteSegurancaTemplate` fixa o algoritmo, deixando às subclasses `aplicavel`, `detectar` e `aoFalhar`. As implementações são injetadas em `MotorAnaliseSeguranca`, ordenadas por `ordem()` e `id()`. Um novo teste pode ser adicionado sem alterar o motor.
- **Strategy (veredito, hook 2)**: `EstrategiaVeredito.decidir(achados)` decide o que fazer com o arquivo. `VereditoSOC` encaminha para revisão; `VereditoCI` aprova ou bloqueia. O motor só produz achados e não decide nada.
- **Adapter/Client**: `GeminiCliente` descreve a API remota com Feign; `GeminiService` adapta chamadas/configuração do Gemini para o domínio de análise.
- **DTO**: contratos HTTP separam a entrada/saída das entidades em fluxos como upload e scan CycloneDX.
- **State machine simples**: `AnaliseJob` usa `StatusJob` (`PENDENTE`, `EM_PROCESSAMENTO`, `CONCLUIDO`, `ERRO`, `REJEITADO`); `AnaliseJobService` altera status e timestamps.
- **Exception translation**: `GlobalExceptionHandler` mapeia exceções para status HTTP e `ErrorResponse`.
- **Enums/Value Objects**: `TipoArquivo`, `Severidade`, `CategoriaTeste`, `StatusJob`, `Decisao` e records como `ContextoAnalise`, `ResultadoAnalise` e `Veredito` modelam valores e estados.

Não há uma camada de domínio independente rica: parte das regras fica nos services, parte em entidades/objetos de análise, e alguns endpoints expõem CRUD diretamente sobre entidades.

## 2. Pastas, classes e relações de dependência

Raiz do código Java: `src/main/java/com/wormless/`.

| Pacote | Responsabilidade e classes relevantes |
|---|---|
| `controller` | Adaptadores REST: `SandboxController`, `DependenciaScanController`, `AuthController`, `AnaliseJobController`, `ArquivoController`, `HistoricoController`, `DashboardController` e controllers CRUD para ameaça, vulnerabilidade, indicador, relatório, remediação, regras, falsos positivos, políticas, pipeline e usuário web. Dependem só de services. |
| `services` | Casos de uso e regras: `SandboxService`, `AnaliseJobService`, `ArquivoService`, `AnaliseIAServiceImpl`, `RelatorioAmeacaService`, `RepositorioScannerService`, `RepositorioDependencyScannerService`, `DependenciaScanService`, `FalsoPositivoService`, `PoliticaBloqueioService`, `DashboardService` e serviços CRUD de entidades. `AnaliseIAService` é a abstração implementada por `AnaliseIAServiceImpl`. Autenticação: `AuthService` (registro, login, usuário autenticado), `JwtService` e `GitHubActionsOidcService`. Integração Gemini: `GeminiService` e o cliente Feign `GeminiCliente`. |
| `services/analise` | Motor estático: `ContextoAnalise`, `TesteSeguranca`, `TesteSegurancaTemplate`, `MotorAnaliseSeguranca`, `ResultadoAnalise`, `Achado`, `TipoArquivo`, `CategoriaTeste` e implementações em `services/analise/testes` (hash, magic bytes/polyglot, indicadores de rede, marcadores PDF, PE, entropia, Word, ZIP). `mitre/TecnicaMitre` associa achados a técnicas MITRE. |
| `services/analise/veredito` | Hook 2: `EstrategiaVeredito`, `VereditoSOC`, `VereditoCI`, o record `Veredito` e o enum `Decisao` (`APROVADO`, `REVISAR`, `BLOQUEADO`). |
| `entities` | Modelo relacional JPA: `Arquivo`, `AnaliseJob`, `RelatorioAmeaca`, `Ameaca`, `IndicadorAmeaca`, `Vulnerabilidade`, `Remediacao`, `DependenciaScan`, `PipelineCICD`, `RegraDeteccao`, `FalsoPositivo`, `PoliticaBloqueio`, `Usuario`, `UsuarioWeb`, `AnalistaSOC` e `User` (autenticação); enums em `entities/enums`, incluindo `Role`. |
| `repository` | Interfaces Spring Data para entidades persistidas (por exemplo `AnaliseJobRepository`, `ArquivoRepository`, `RelatorioAmeacaRepository`, `DependenciaScanRepository` e `UserRepository`). |
| `dto/request`, `dto/response` | Entradas e saídas da API, como `ArquivoUploadDTO`, `RepositorioRequestDTO`, `DependencyScanRequestDTO`, `RegisterRequest`, `LoginRequest`, `AnaliseJobResponseDTO`, `AchadoDTO`, `RelatorioIADTO`, `LoginResponse` e `DependencyScanResponseDTO`. Também os contratos do Gemini, `GeminiRequest` e `GeminiResponse`. |
| `exception` | Exceções de negócio e `GlobalExceptionHandler`/`ErrorResponse`. |
| `config` | `AppConfig` e `DataSeeder` para configuração e carga inicial; `SecurityConfig` e `JwtAuthenticationFilter` para segurança HTTP. |

### Dependências principais entre classes

```text
SandboxController
 ├─ SandboxService
 │   ├─ ArquivoService → ArquivoRepository
 │   ├─ AnaliseJobService → AnaliseJobRepository
 │   ├─ MotorAnaliseSeguranca → List<TesteSeguranca> → Testes concretos
 │   ├─ VereditoSOC / VereditoCI (EstrategiaVeredito)
 │   ├─ AnaliseIAService → AnaliseIAServiceImpl
 │   │   ├─ GeminiService → GeminiCliente → API Google Gemini
 │   │   ├─ AmeacaService → AmeacaRepository
 │   │   ├─ VulnerabilidadeService → VulnerabilidadeRepository
 │   │   └─ RemediacaoService → RemediacaoRepository
 │   └─ RelatorioAmeacaService → RelatorioAmeacaRepository
 ├─ RepositorioScannerService (triagem rápida via JGit)
 └─ AuthService → UserRepository (resolve usuário autenticado)

AuthController
 └─ AuthService → UserRepository, PasswordEncoder, JwtService

DependenciaScanController
 ├─ GitHubActionsOidcService (valida assinatura/issuer/audience/claims/allowlist)
 ├─ RepositorioDependencyScannerService (converte CycloneDX em DTO)
 └─ DependenciaScanService → DependenciaScanRepository (CRUD separado)
```

Os demais controllers tendem a depender de um service da mesma área, e esse service de um repository. Exceções notáveis: `DashboardService` agrega múltiplos repositories; `FalsoPositivoService` coordena falsos positivos, indicadores, regras e usuários; `HistoricoController` combina serviços de job/relatório e `AuthService`.

### Relações entre entidades persistidas

- `User` (autenticação) **1:N** `Arquivo` via proprietário; `Arquivo` também pode estar associado a `UsuarioWeb`.
- `Arquivo` **1:1** `AnaliseJob` (a coluna `arquivo_id` é única e obrigatória no job).
- `PipelineCICD` **1:N** `AnaliseJob`; job pode não ter pipeline, por exemplo no upload comum.
- `AnaliseJob` **1:1** `RelatorioAmeaca`; job também tem **1:N** `DependenciaScan`.
- `RelatorioAmeaca` **1:N** `IndicadorAmeaca` (cascade all/orphan removal); cada indicador pode apontar para `Ameaca`.
- `Ameaca` agrupa vulnerabilidades e uma remediação (ver mapeamentos em `Ameaca`); `Vulnerabilidade` também pode referenciar `DependenciaScan` no caso do modelo de scan.
- `FalsoPositivo` registra a classificação de um indicador por um `AnalistaSOC`; `RegraDeteccao` participa da configuração/métricas.

O escopo de ownership é aplicado explicitamente no endpoint de consulta de análise (`consultarResultadoDoUsuario`) e no histórico/relatório de usuário. Endpoints de CRUD administrativos usam autorização por rota, conforme `SecurityConfig`.

## 3. Camada de serviço e regras de negócio

### Análise de arquivo (`SandboxService`)

1. `validarUpload` exige arquivo, nome não vazio e conteúdo não vazio; permite somente extensões `.pdf`, `.doc`, `.exe` e `.zip`; limita a 100 MiB. A extensão decide o tipo aceito, não o MIME; assinatura incompatível deve virar achado, não rejeição do upload.
2. O arquivo é copiado para um caminho temporário, seus metadados são registrados e cria-se um `AnaliseJob` em `PENDENTE`.
3. O job passa para `EM_PROCESSAMENTO`, lê os bytes e cria `ContextoAnalise` com nome, MIME declarado, tamanho, conteúdo ISO-8859-1 e SHA-256.
4. O motor executa todos os `TesteSeguranca`, em ordem determinística, e consolida `Achado`s. `ResultadoAnalise` calcula severidade geral como o maior achado; três ou mais achados `ALTA`/`CRITICA` elevam a severidade em um nível. `ResultadoAnalise` não decide se há ameaça: isso cabe ao veredito (passo 6).
5. Achados são guardados no campo texto `AnaliseJob.resultadoBruto`; uma versão legível é enviada à análise de IA e o relatório é persistido.
6. A estratégia de veredito decide o desfecho a partir dos achados (ver "Veredito" abaixo). Bloqueio leva o job a `REJEITADO`; qualquer outra decisão leva a `CONCLUIDO`.
7. Resposta contém status, flag de ameaça, severidade, `veredito` e `justificativaVeredito`, descrições e `AchadoDTO`s, mais relatório de IA quando disponível. Enquanto o job não está encerrado (`CONCLUIDO` ou `REJEITADO`), `veredito` vem `null` e a flag de ameaça vem `false`.

O ciclo de status esperado é `PENDENTE → EM_PROCESSAMENTO → CONCLUIDO | REJEITADO`; serviços também expõem transição para `ERRO`, mas o caminho principal de `SandboxService` não chama `marcarErro` quando há exceção. A execução observada é síncrona. `consultarResultadoDoUsuario` mascara ausência e falta de ownership como “análise não encontrada”.

O método `iniciarAnaliseDeRepositorio` clona shallow com JGit para pasta temporária, resolve o caminho real, impede que o arquivo resolvido saia da raiz do clone, verifica arquivo regular, cria arquivo/job vinculados a `PipelineCICD` e reutiliza o motor e a análise IA. A pasta é limpa em `finally`.

### Veredito (`services/analise/veredito`, hook 2)

`SandboxService` escolhe a estratégia pelo job: com `PipelineCICD` (deep-scan de repositório) usa `VereditoCI`; sem pipeline (upload manual) usa `VereditoSOC`. A mesma regra vale na consulta posterior, que recalcula o veredito a partir de `resultadoBruto`, sem coluna própria no banco.

| Estratégia | Regra | Decisões possíveis |
|---|---|---|
| `VereditoSOC` | Severidade geral `MEDIA` ou maior vai para revisão do analista | `APROVADO`, `REVISAR` (nunca bloqueia) |
| `VereditoCI` | Severidade geral maior ou igual ao limiar bloqueia; sem achados nunca bloqueia | `APROVADO`, `BLOQUEADO` (nunca pede revisão) |

O limiar do CI vem de `wormless.veredito.ci.limiar` (variável `WORMLESS_VEREDITO_CI_LIMIAR`, padrão `ALTA`). A flag `ameacaDetectada` da resposta é verdadeira para qualquer decisão diferente de `APROVADO`. Para uma nova política, implemente `EstrategiaVeredito` e escolha-a em `SandboxService`.

### Análise com IA e relatório (`AnaliseIAServiceImpl`)

- Se não há achados (`resultadoBruto` vazio), gera relatório de severidade `BAIXA`, sem chamar IA.
- Com achados, pede ao Gemini JSON com severidade, resumo, ameaça, comportamento, CVE, vulnerabilidade e remediação.
- Remove cercas Markdown antes de parsear JSON. Se comunicação ou parsing falhar, retorna relatório `ALTA` indicando revisão manual; não perde a informação de que a sandbox detectou ameaça.
- Severidade inválida retornada pela IA cai para `ALTA` por segurança.
- Persiste `Ameaca`, `Vulnerabilidade`, `Remediacao` e associa indicadores às linhas do texto bruto, relatório e ameaça.

### Regras dos serviços de apoio

- `ArquivoService`: valida presença, formato (MIME não vazio) e tamanho antes de salvar; busca exige IDs/nome; ausências viram `ResourceNotFoundException`.
- `AnaliseJobService`: centraliza estado/timestamps, busca por status e monta histórico paginado a partir dos jobs e relatórios.
- `RelatorioAmeacaService`: exige relatório e job associados, preenche data de geração se ausente; busca por análise/usuário ou severidade.
- `RegraDeteccaoService`: lista regras ativas/todas e permite marcar regra para ignorar métricas futuras.
- `FalsoPositivoService`: coordena marcação de indicador como falso positivo e a relação com analista/regra (regra completa está nessa classe).
- `DependenciaScanService`: CRUD/consultas das dependências persistidas por job/nome/versão; valida argumentos e sinaliza ausência. Esse serviço não é usado no endpoint que recebe e converte o SBOM.
- `RepositorioDependencyScannerService`: valida estrutura e limites do SBOM, traduz componentes e advisories em achados e marca análise incompleta quando há avisos.
- `RepositorioScannerService`: triagem superficial do repositório; lista arquivos PDF/DOC/EXE/ZIP/SH e procura marcadores PEM de chave privada.
- `DashboardService`: agrega consultas de jobs, ameaças, vulnerabilidades, falsos positivos e relatórios para DTO.
- Serviços CRUD de `Ameaca`, `Vulnerabilidade`, `IndicadorAmeaca`, `Remediacao`, `PipelineCICD`, `PoliticaBloqueio`, `Usuario` e `UsuarioWeb` implementam persistência e consultas específicas; detalhes estão nas respectivas classes.

## 4. Integrações, entradas e retornos

### API e autenticação

- `POST /auth/register` (`RegisterRequest`): `AuthService.registrar` grava a senha com BCrypt e cria usuário `CLIENT`; resposta `201` sem corpo.
- `POST /auth/login` (`LoginRequest`): `AuthService.login` valida credenciais e emite JWT assinado contendo subject=email e claim `role`; retorna `LoginResponse` `{token, role}`.
- `JwtAuthenticationFilter` lê `Authorization: Bearer ...`, valida por `JwtService` e popula o `SecurityContext`. `SecurityConfig` é stateless, habilita CORS para origem configurada e restringe rotas por role.
- Rotas `/sandbox/analises` e `/sandbox/repositorio/triagem`, além de `/dependencias/scan`, são `permitAll` na camada de rotas; a análise de arquivo associa proprietário quando existe principal. `/dependencias/scan` realiza validação OIDC própria.

### Entrada de arquivo

- `POST /sandbox/analises` recebe `multipart/form-data` (`ArquivoUploadDTO`), opcionalmente associa o usuário autenticado, e retorna `201 AnaliseJobResponseDTO` após processar a análise.
- `GET /sandbox/analises/{id}` retorna resultado apenas ao proprietário do job, em formato `AnaliseJobResponseDTO`.
- Exceções de tipo, tamanho, negócio e processamento são mapeadas para `415`, `413`, `400` e `500`, respectivamente, com corpo `ErrorResponse`.

### Integração Gemini

- `AnaliseIAServiceImpl` compõe `GeminiRequest` (conteúdo textual/prompt) e chama `GeminiService.gerar`.
- `GeminiService` escolhe um dos modelos configurados e chama `GeminiCliente` por POST `/v1beta/models/{model}:generateContent`, enviando `x-goog-api-key` e JSON.
- Entrada remota: prompt montado com resultados da esteira; retorno remoto: `GeminiResponse`, cujo texto é extraído e interpretado como JSON. A saída interna é persistida em relatório/ameaça/vulnerabilidade/remediação/indicadores. Em falha, a resposta degrada para relatório de severidade alta e revisão manual.
- Timeout Feign configurado: conexão 15 s, leitura 120 s.

### Integração GitHub Actions + OSV Scanner (dependências)

1. `action.yml` executa versão fixada da OSV Scanner no checkout Maven, produzindo SBOM CycloneDX 1.5. O runner resolve o grafo, incluindo transitivas; a API não clona esse repositório e não consulta OSV.
2. Script valida SBOM com `jq`, pede token OIDC ao endpoint de runtime do GitHub usando as variáveis `ACTIONS_ID_TOKEN_REQUEST_*` e envia apenas metadados + SBOM + possíveis avisos.
3. `POST /dependencias/scan`: body `DependencyScanRequestDTO` (`repository`, `ref`, `commitSha`, `scanReport`, `scannerWarnings`) e Bearer OIDC. Controller valida token e invoca `RepositorioDependencyScannerService`.
4. `GitHubActionsOidcService` valida JWT assinado com JWKs do issuer GitHub, issuer padrão, audience configurada, allowlist `WORMLESS_GITHUB_OIDC_ALLOWED_REPOSITORIES` e igualdade entre claims `repository/ref/sha` e request. Só permite eventos `push`, `pull_request`, `workflow_dispatch`. Sem allowlist retorna `503`; token inválido `401`; mismatch não autorizado `403`.
5. Scanner converte `components` e `vulnerabilities/affects` em `DependencyScanResponseDTO`: `dependenciesScanned`, quantidade de componentes vulneráveis, flag `vulnerabilitiesFound`, findings com pacote/versão/manifest/advisories e warnings. Máximo: 10.000 componentes e 10.000 vulnerabilidades. SBOM inválido ou excesso torna `analysisComplete=false`.
6. Action publica resumo no Step Summary e falha o job se HTTP não for 2xx, resposta não tiver `analysisComplete`, análise incompleta ou houver vulnerabilidades. Aviso de falha do scanner sem vulnerabilidades também requer revisão.

O endpoint atualmente **converte e retorna** o SBOM; não persiste o resultado usando `DependenciaScanService`. O caminho de persistência `DependenciaScan` é independente.

### Integração Git (JGit)

- `POST /sandbox/repositorio/triagem`: `RepositorioRequestDTO` com URL; clona o repositório, inspeciona arquivos em modo raso e retorna `List<ArquivoSuspeitoDTO>` (nome, caminho relativo, motivo). Remove diretório temporário ao final.
- `POST /sandbox/repositorio/deep-scan`: recebe URL e caminho; clona shallow, analisa um arquivo compatível com o fluxo de upload e retorna `AnaliseJobResponseDTO`. Usa `VereditoCI`: arquivo bloqueado volta com `status: "REJEITADO"` e `veredito: "BLOQUEADO"`.

### MySQL/JPA

Repositories Spring Data fazem as consultas e gravações. `@Transactional` delimita operações de negócio; relações lazy são usadas em pontos do modelo. A configuração atual usa Hibernate `ddl-auto=update`, não migrações versionadas visíveis no repositório.

## 5. Fluxo dos objetos do sistema

### Upload e análise estática

```mermaid
sequenceDiagram
    actor Cliente
    participant C as SandboxController
    participant S as SandboxService
    participant A as ArquivoService / ArquivoRepository
    participant J as AnaliseJobService / Repository
    participant M as MotorAnaliseSeguranca
    participant T as TesteSeguranca*
    participant V as EstrategiaVeredito
    participant IA as AnaliseIAServiceImpl
    participant G as GeminiService / Gemini API
    participant R as RelatorioAmeacaService / Repository

    Cliente->>C: multipart ArquivoUploadDTO
    C->>S: iniciarAnalise(dto, proprietário?)
    S->>S: validar extensão/tamanho/conteúdo
    S->>A: salvar metadados do Arquivo
    A-->>S: Arquivo persistido
    S->>J: criar job PENDENTE e iniciar
    S->>M: ContextoAnalise (bytes + SHA-256)
    M->>T: executar em ordem
    T-->>M: List<Achado>
    M-->>S: ResultadoAnalise
    S->>J: persistir resultadoBruto
    S->>IA: achados formatados + job
    IA->>G: prompt JSON
    G-->>IA: GeminiResponse/texto JSON
    IA->>R: persistir relatório e associações
    S->>V: decidir(achados)
    V-->>S: Veredito
    S->>J: concluir job (ou rejeitar, se BLOQUEADO)
    S-->>C: AnaliseJobResponseDTO
    C-->>Cliente: 201 + resultado
```

### Dependências CI/CD

```mermaid
sequenceDiagram
    participant GH as GitHub Actions
    participant OSV as OSV Scanner
    participant OIDC as GitHub OIDC
    participant C as DependenciaScanController
    participant V as GitHubActionsOidcService
    participant S as RepositorioDependencyScannerService

    GH->>OSV: checkout Maven + scan
    OSV-->>GH: SBOM CycloneDX
    GH->>OIDC: solicitar token (audience Wormless)
    OIDC-->>GH: JWT OIDC
    GH->>C: POST /dependencias/scan (JWT + metadados + SBOM)
    C->>V: validar claims, audience e allowlist
    V-->>C: autorizado
    C->>S: converter SBOM
    S-->>C: DependencyScanResponseDTO
    C-->>GH: findings, warnings, flags
    GH->>GH: registrar resumo e aplicar política de bloqueio
```

### Ciclo e principais objetos

1. A entrada HTTP é desserializada em DTO (ou multipart) pelo controller.
2. O serviço valida, cria objetos de domínio/entidades e coordena o caso de uso.
3. `ContextoAnalise` é uma fotografia imutável dos bytes; `TesteSeguranca` produz `Achado`; `ResultadoAnalise` calcula agregados e serialização; `EstrategiaVeredito` transforma os achados em `Veredito`.
4. Entidades são gravadas via repositories e ligadas por IDs/relacionamentos JPA.
5. A resposta é convertida em DTO; entidades não são o contrato principal dos fluxos de análise.
6. Exceções não tratadas pelo caso de uso sobem para `GlobalExceptionHandler` e viram erro HTTP padronizado.

## 6. Pontos úteis para a primeira exploração

- Comece em `WormlessApplication`, `SecurityConfig` e `SandboxController` para entender inicialização, segurança e API de análise.
- Leia `SandboxService` junto de `MotorAnaliseSeguranca`, `TesteSeguranca`, `ResultadoAnalise` e os testes concretos (em `services/analise`) para entender o núcleo de análise; depois `EstrategiaVeredito` e suas implementações em `services/analise/veredito`.
- Para resultados e persistência, acompanhe `AnaliseIAServiceImpl`, `RelatorioAmeacaService` e as entidades associadas.
- Para o scan de dependências, leia `action.yml`, `DependenciaScanController`, `GitHubActionsOidcService` e `RepositorioDependencyScannerService`.
- `src/test/java` contém testes de aplicação, integração, exceções, sandbox e tipos/formatos analisados.
- Configuração local e variáveis estão em `README.md`, `application.properties` e `docker-compose.yml`.

## Observações de implementação

- `@EnableAsync` existe, mas os fluxos descritos não usam `@Async` e o upload responde após a análise completa.
- `PoliticaBloqueio.avaliar` também compara severidade com um limite, mas olha a severidade do relatório da IA e não é chamada pelo fluxo de análise; o bloqueio efetivo do deep-scan é feito pelo `VereditoCI`.
- `DependenciaScanController` recebe o SBOM e responde com o resultado de conversão, enquanto `DependenciaScanService` e suas entidades oferecem consultas/persistência separadas.
- `AnaliseJobController`/controllers CRUD expõem operações administrativas genéricas sobre entidades; diferem dos endpoints de caso de uso em `/sandbox`.
- Alguns campos guardam caminhos temporários (`Arquivo.caminhoTemporario`), mas o fluxo de upload não mostra limpeza do arquivo temporário após concluir. O deep scan limpa o clone no `finally`.

## Aprofundamento: dependências entre `controller`, segurança, `entities` e `exception`

### 1. Direção das dependências

O sentido das dependências é:

```text
controller → services → repository → entities
     │             │                         │
     └── DTOs      └── exception             └── enums / associações JPA

config (SecurityConfig, JwtAuthenticationFilter) → services.JwtService
services.AuthService → repository.UserRepository → entities.User
services.GitHubActionsOidcService → exception HTTP do Spring (OIDC)
exception → DTO ErrorResponse
```

`controller` é a borda HTTP: recebe JSON, multipart, path/query params e `Principal`; chama serviços; escolhe status/corpo de resposta. O filtro JWT (em `config`) intercepta requisições antes do controller; quando o controller precisa da identidade para aplicar ownership, pede a `AuthService.buscarPorEmail`, nunca ao repositório. `entities` não deveriam depender de controllers; elas contêm estado, associações JPA e algumas regras locais (`FalsoPositivo.aplicar`, `PoliticaBloqueio.avaliar`). `exception` é dependência de saída dos serviços/validações e traduz falhas para o contrato HTTP.

### 2. Controllers: quem depende de quem

| Controller | Dependências diretas | Papel e vínculo de segurança |
|---|---|---|
| `SandboxController` (`/sandbox`) | `SandboxService`, `RepositorioScannerService`, `AuthService` | Resolve o `Principal` para `User` ao iniciar upload; delega upload/consulta e triagem/deep scan. Consulta de análise passa o ID do usuário para validar ownership no service. |
| `DependenciaScanController` (`/dependencias`) | `GitHubActionsOidcService`, `RepositorioDependencyScannerService`, `DependenciaScanService` | Para `/scan`, lê o header Bearer, valida OIDC e converte SBOM. Outros endpoints fazem CRUD/consulta de `DependenciaScan`. |
| `HistoricoController` (`/me/relatorios`) | `AnaliseJobService`, `RelatorioAmeacaService`, `AuthService` | Extrai email de `Principal`, resolve o usuário e pede histórico/relatório filtrado pelo proprietário. Limita paginação a `tamanho` 1–100 e página não negativa. |
| `AuthController` (`/auth`) | `AuthService` | Registro/login são endpoints públicos. O service cria usuário de autenticação com role `CLIENT`; em login devolve JWT e role. |
| `ArquivoController` (`/arquivos`) | `ArquivoService` e entidade `Arquivo` | CRUD em termos de entidade. Autorização é feita pela regra de rota do `SecurityConfig`, não por checagem de proprietário local neste controller. |
| `AnaliseJobController` (`/analises`) | `AnaliseJobService`, entidade `AnaliseJob`, enum `StatusJob` | CRUD e transições/status do job. Não recebe `Principal` nem faz checagem de ownership; o acesso é restringido pela regra de rota. |
| `FalsoPositivoController` | `FalsoPositivoService`, DTO `MarcarFalsoPositivoDTO`, entidade `FalsoPositivo` | Pede ao service para marcar, salvar, remover ou consultar. A identidade do analista no fluxo de marcação vem do ID informado no DTO, não diretamente do `Principal`. |
| `AmeacaController`, `VulnerabilidadeController`, `IndicadorAmeacaController`, `RelatorioAmeacaController`, `RemediacaoController` | Service correspondente e entidade de resposta/entrada | Operações de leitura/escrita de objetos do domínio; regras de role são globais por rota. |
| `RegraDeteccaoController`, `PoliticaBloqueioController`, `PipelineCICDController` | Service correspondente e entidade de domínio | Gestão de regra, avaliação de política por relatório e pipelines. |
| `UsuarioWebController` | `UsuarioWebService`, entidade `UsuarioWeb` | Gestão do perfil de usuário web do modelo de domínio; não é o mesmo objeto de autenticação `User`. |
| `DashboardController` | `DashboardService` | Expõe visão agregada, sem manipulação direta de entidades no controller. |

As respostas de alguns controllers são entidades JPA diretamente, enquanto fluxos de uso principal usam DTOs. Portanto a fronteira DTO/entidade não é uniforme. `@JsonIgnore` em relacionamentos reduz ciclos e exposição de alguns vínculos, mas não substitui DTOs para definir de forma estável o contrato público.

### 3. Segurança: autenticação, autorização e identidade

As classes de segurança estão distribuídas pelas camadas: `SecurityConfig` e `JwtAuthenticationFilter` em `config`; `AuthService`, `JwtService` e `GitHubActionsOidcService` em `services`; `User` e `Role` em `entities`; `UserRepository` em `repository`.

#### JWT da aplicação

1. `AuthController.register` delega a `AuthService.registrar`, que codifica a senha com o `PasswordEncoder` BCrypt e grava `User` via `UserRepository`; o papel inicial é `CLIENT`.
2. `AuthController.login` delega a `AuthService.login`, que localiza por email, compara hash, e pede ao `JwtService` um token assinado. O token contém `sub=email`, `role`, `iat` e `exp`.
3. `JwtAuthenticationFilter` roda uma vez por request. Para `Authorization: Bearer`, chama `JwtService.parseClaims`; se válido, monta autenticação cujo principal é o email e cuja authority é `ROLE_<role>`.
4. `SecurityConfig` é stateless, desliga CSRF, define CORS e aplica regras de rota. O filtro é inserido antes de `UsernamePasswordAuthenticationFilter`.

Mapa de autorização configurado em `SecurityConfig`:

| Padrão | Acesso |
|---|---|
| `/auth/**` | Público |
| `POST /sandbox/analises` e `POST /sandbox/repositorio/triagem` | Público na camada de rota |
| `POST /dependencias/scan` | Público na camada JWT da aplicação; exige OIDC dentro do controller |
| `/sandbox/**` | `CLIENT`, `SOC_ANALYST` ou `SOC_ADMIN` |
| `/soc/**` | `SOC_ANALYST` ou `SOC_ADMIN` |
| `/admin/**` | `SOC_ADMIN` |
| `/me/**` | Qualquer usuário autenticado com os três roles conhecidos |
| `/relatorios/**` | `SOC_ANALYST` ou `SOC_ADMIN` |
| `/analises/**`, `/arquivos/**` | `SOC_ANALYST` ou `SOC_ADMIN` |
| Outros caminhos | Autenticado |

Observação: controllers de gestão com caminhos como `/falsos-positivos`, `/regras-deteccao` e `/politicas-bloqueio` caem na regra final `authenticated()` se não estiverem sob `/soc/**` ou `/admin/**`. Isso significa que a role efetiva dessas APIs não é automaticamente SOC só por lidarem com dados de SOC; confira e ajuste `SecurityConfig` se o contrato desejado for mais restrito.

#### OIDC da GitHub Action

`GitHubActionsOidcService` é uma validação paralela ao JWT local. Ele decodifica tokens com JWK set público do issuer GitHub, valida issuer e audience, depois confere allowlist de `owner/repo` e consistência entre claims (`repository`, `ref`, `sha`, `event_name`) e os mesmos metadados no body. `DependenciaScanController` exige `Bearer` e faz essa validação explicitamente antes de converter o SBOM. O `permitAll` do Spring Security só significa que o filtro JWT da aplicação não exige sessão/JWT local para a rota; não elimina a verificação OIDC.

#### Duas identidades de usuário no modelo

Há dois conceitos separados:

- `com.wormless.entities.User` mapeia `auth_users`; tem email, hash de senha e `Role`. É a identidade usada pelo login, JWT e `Principal`.
- `com.wormless.entities.Usuario` é uma classe abstrata JPA em `users` (`JOINED`), com subclasses `UsuarioWeb` e `AnalistaSOC`; representa registros de domínio e relações com arquivos/falsos positivos.

Não há associação explícita entre `User` e `Usuario` por ID/email, apesar de agora estarem no mesmo pacote `entities`. `Arquivo` pode apontar tanto para `UsuarioWeb` (`usuario_web_id`) quanto para `User` (`auth_user_id`/`proprietario`). O upload atual grava o segundo vínculo. Já `FalsoPositivoService` busca um `entities.Usuario` pelo service e exige que seja `AnalistaSOC`; isso não é provado pelo JWT do usuário atual no controller. É uma distinção relevante para autorização, auditoria e futura unificação de identidades.

### 4. `entities`: relações e efeito no fluxo

```mermaid
erDiagram
    AUTH_USER ||--o{ ARQUIVO : proprietario
    USUARIO_WEB ||--o{ ARQUIVO : arquivos
    ARQUIVO ||--|| ANALISE_JOB : arquivo
    PIPELINE_CICD ||--o{ ANALISE_JOB : execucoes
    ANALISE_JOB ||--o| RELATORIO_AMEACA : relatorio
    ANALISE_JOB ||--o{ DEPENDENCIA_SCAN : dependencias
    RELATORIO_AMEACA ||--o{ INDICADOR_AMEACA : indicadores
    AMEACA ||--o{ INDICADOR_AMEACA : classifica
    AMEACA ||--o{ VULNERABILIDADE : possui
    AMEACA ||--o| REMEDIACAO : remediacao
    DEPENDENCIA_SCAN ||--o{ VULNERABILIDADE : vulnerabilidades
    ANALISTA_SOC ||--o{ FALSO_POSITIVO : registra
    INDICADOR_AMEACA ||--o| FALSO_POSITIVO : classificado
    REGRA_DETECCAO ||--o{ FALSO_POSITIVO : regra
```

Detalhes que afetam dependências e persistência:

- `AnaliseJob` é o eixo do histórico: liga arquivo, pipeline opcional, relatório e scans de dependência; também guarda `resultadoBruto` em coluna `TEXT`.
- `RelatorioAmeaca` é 1:1 com job e dono da coleção de indicadores; `cascade = ALL` e `orphanRemoval = true` estão nesta coleção.
- `IndicadorAmeaca` é o elo entre evidência de linha, relatório e ameaça. `FalsoPositivo` tem relação 1:1 obrigatória com indicador e aplica mudança de status.
- `Ameaca` agrega indicadores, vulnerabilidades e remediação; `Vulnerabilidade` também pode apontar para `DependenciaScan`, permitindo dois contextos de origem.
- `Remediacao.ameaca_id` é único e obrigatório; `Remediacao.referencias` vira tabela de coleção `remediacao_referencias`.
- `PipelineCICD` é opcional no job; `FalsoPositivo.getOrigemRepositorio()` usa esse vínculo para exibir repositório ou “Upload Manual”.
- Enums persistidos como string (`EnumType.STRING`) guardam estados/severidades legíveis; mudar o nome de um valor enum pode exigir migração/compatibilidade de dados.
- `FetchType.LAZY` aparece em associações que podem precisar permanecer dentro de transação para evitar acesso tardio; cuidado ao serializar entidade JPA diretamente no controller.

`PoliticaBloqueio.avaliar(RelatorioAmeaca)` implementa regra local: retorna `false` se relatório/severidade/limite forem nulos; caso contrário bloqueia quando severidade do relatório é maior ou igual ao limite, usando a ordem de `Severidade` (`BAIXA < MEDIA < ALTA < CRITICA`).

### 5. `exception`: propagação até a resposta HTTP

#### Hierarquia principal

```text
RuntimeException
├─ BusinessException
│  ├─ TipoArquivoNaoSuportadoException  → 415
│  └─ ArquivoMuitoGrandeException       → 413
├─ ResourceNotFoundException            → 404
└─ ProcessamentoArquivoException        → 500 (preserva causa)

IllegalArgumentException                → 400
demais Exception                         → 500 genérico
```

`GlobalExceptionHandler` (`@RestControllerAdvice`) transforma as falhas conhecidas em `ErrorResponse(timestamp, status, error, message, path)`. Também trata multipart ausente/inválido (`400`), limite do container multipart (`413`) e erros de binding/Bean Validation (`400`). Falhas internas de processamento e não mapeadas são logadas; as não mapeadas retornam mensagem genérica para não vazar detalhe interno.

| Origem típica | Exceção | Resultado HTTP |
|---|---|---|
| `SandboxService.validarUpload` | `BusinessException` | 400 |
| extensão não permitida no upload | `TipoArquivoNaoSuportadoException` | 415 |
| upload acima de 100 MiB | `ArquivoMuitoGrandeException` ou `MaxUploadSizeExceededException` do Spring | 413 |
| service de arquivo/relatório/scan não encontra ID ou resultado | `ResourceNotFoundException` | 404 |
| leitura/preparação de arquivo falha | `ProcessamentoArquivoException` | 500 |
| binding de DTO, paginação inválida e algumas buscas de CRUD | `BindException` ou `IllegalArgumentException` | 400 |
| allowlist OIDC vazia/token inválido/claims incompatíveis | `ResponseStatusException` emitida por Spring Security/service | 503/401/403 |

`ResourceNotFoundException` não é usado uniformemente: alguns services lançam `IllegalArgumentException` para registro inexistente, então o status resultante é 400 em vez de 404. A classe `GlobalExceptionHandler` possui handlers específicos para subclasses de `BusinessException`; o Spring escolhe o handler mais específico. Erros gerados pelo filtro de segurança antes do controller seguem o tratamento de Spring Security e não necessariamente o formato `ErrorResponse`.

### 6. Leitura prática de uma requisição protegida

Para debugar uma rota autenticada, siga esta ordem: `SecurityConfig` escolhe a regra pelo path/método → `JwtAuthenticationFilter` valida assinatura/expiração e cria principal/authority → controller recebe `Principal` ou segue sem usá-lo → service executa validações e aplica ownership/regras → repository carrega/grava entidades → exceções voltam ao advice (ou ao handler de segurança) → controller/advice produz status e corpo. O ponto de autorização da rota e o ponto de autorização do recurso são diferentes: ter role para acessar `/sandbox/**` não garante por si só que o job consultado pertence ao usuário; essa checagem está no service de consulta.
