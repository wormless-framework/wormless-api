# Guia de onboarding técnico — Wormless API

Este guia reflete o código atual do repositório após as alterações recentes. O sistema é uma API de análise de arquivos e triagem de repositórios, com dados SOC, relatórios por IA e integração com GitHub Actions.

## 1. Estrutura, arquitetura e padrões

O projeto usa Java 25, Spring Boot, Spring MVC, Spring Data JPA, MySQL e Spring Security. É um monólito organizado por responsabilidade, com arquitetura em camadas:

```text
HTTP -> controller -> service -> repository -> entities/JPA -> MySQL
                         |-> motor de análise / Gemini / Git / OIDC
```

- `controller`: endpoints REST, leitura de entradas, status HTTP e delegação.
- `services`: casos de uso e coordenação entre análise, domínio, persistência e integrações.
- `repository`: interfaces Spring Data JPA e consultas ao banco.
- `entities`: entidades JPA, relações e comportamentos pontuais do domínio.
- `dto/request`, `dto/response`: contratos HTTP específicos; há controllers que ainda expõem entidades.
- `analise`: contexto de arquivo, testes de segurança, consolidação de achados e tipos auxiliares.
- `integrations`: clientes Feign externos (Gemini e Sandbox).
- `security`, `config`, `exception`: autenticação/autorização, configuração e tradução de falhas.

Padrões/mecanismos identificáveis:

- **Service Layer + Repository** para separar HTTP, casos de uso e persistência.
- **DTO** para separar alguns contratos HTTP das entidades.
- **Dependency Injection** do Spring por construtor.
- **Strategy** no contrato `TesteSeguranca`: cada teste é uma estratégia independente injetada no motor.
- **Composite/registry por coleção** em `MotorAnaliseSeguranca`, que recebe todas as implementações Spring de `TesteSeguranca` e as executa ordenadas.
- **Template Method** em `TesteSegurancaTemplate`, que define validação, aplicabilidade, captura de falha e delega a detecção à subclasse.
- **Adapter/Client** nos clientes Feign `GeminiCliente` e `SandboxCliente`.
- **Porta de serviço** `AnaliseIAService` com implementação `AnaliseIAServiceImpl`.
- **Filter Chain** para JWT e **Controller Advice** para erros HTTP.
- `ContextoAnalise`, `Achado`, `ResultadoAnalise` e DTOs record são imutáveis; `ResultadoAnalise` agrega e deriva propriedades dos achados.

## 2. Pacotes, classes e dependências

### Dependências por fluxo

| Fluxo | Caminho principal | Objetos principais |
|---|---|---|
| Upload e análise | `SandboxController -> SandboxService -> ArquivoService`, `AnaliseJobService`, `MotorAnaliseSeguranca`, `AnaliseIAService`, `RelatorioAmeacaService` | `ArquivoUploadDTO`, `ContextoAnalise`, `ResultadoAnalise`, `AnaliseJobResponseDTO` |
| Testes de segurança | `MotorAnaliseSeguranca -> List<TesteSeguranca> -> TesteSegurancaTemplate -> detectar()` | `Achado`, `CategoriaTeste`, `TecnicaMitre`, `Severidade` |
| Relatório IA | `AnaliseIAServiceImpl -> GeminiService -> GeminiCliente`; também usa `AmeacaService`, `VulnerabilidadeService`, `RemediacaoService` | `GeminiRequest/Response`, `RelatorioAmeaca`, `RelatorioIADTO` |
| Triagem Git | `SandboxController -> RepositorioScannerService` | `RepositorioRequestDTO -> List<ArquivoSuspeitoDTO>` |
| Deep scan Git | `SandboxController -> SandboxService -> JGit`, `MotorAnaliseSeguranca`, serviços de arquivo/job/IA/relatório, `PipelineCICDRepository` | Mesmo contexto/resultado do upload, associado a pipeline |
| Dependências CI | `DependenciaScanController -> GitHubActionsOidcService -> RepositorioDependencyScannerService` | `DependencyScanRequestDTO -> DependencyScanResponseDTO` |
| CRUD de dependências | `DependenciaScanController -> DependenciaScanService -> DependenciaScanRepository` | `DependenciaScan`, `Vulnerabilidade` |
| Falso positivo | `FalsoPositivoController -> FalsoPositivoService -> IndicadorAmeacaService`, `RegraDeteccaoService`, `UsuarioService` | `FalsoPositivo`, `MarcarFalsoPositivoDTO` |
| Histórico/dashboard | `HistoricoController -> AnaliseJobService`; `DashboardController -> DashboardService` | `HistoricoRelatorioDTO`, `DashboardResponseDTO` |
| Login | `AuthController -> UserRepository`, `PasswordEncoder`, `JwtService` | `security.User`, JWT |

O padrão CRUD nos controllers de ameaça, vulnerabilidade, remediação, indicador, relatório, regra, política, usuário, arquivo e pipeline é `Controller -> Service -> Repository`. Interfaces `JpaRepository` implementam o acesso real via Spring Data.

### Relações JPA centrais

- `Usuario` é abstrata e usa herança `JOINED`; `AnalistaSOC` e `UsuarioWeb` estendem essa entidade. `security.User` é outra entidade, voltada ao login, e não herda de `Usuario`.
- `Arquivo` pode apontar para `UsuarioWeb` e para o proprietário de autenticação `security.User`. `AnaliseJob` tem vínculo 1:1 com arquivo e N:1 opcional com `PipelineCICD`.
- `AnaliseJob` possui relatório 1:1 e vários registros `DependenciaScan`. `RelatorioAmeaca` possui muitos indicadores.
- `IndicadorAmeaca` referencia relatório e ameaça. `Ameaca` agrega indicadores/vulnerabilidades e tem `Remediacao` 1:1.
- `Vulnerabilidade` referencia ameaça ou dependência. `FalsoPositivo` associa um indicador (1:1), `RegraDeteccao` e `AnalistaSOC`.

## 3. Camada de serviço e regras de negócio

### Upload e deep scan (`SandboxService`)

`validarUpload` verifica, nesta ordem: arquivo presente, nome presente, não vazio, extensão suportada e tamanho máximo de 100 MiB. As extensões aceitas por `TipoArquivo` são `.pdf`, `.doc`, `.exe` e `.zip`. A extensão define o tipo aceito; MIME declarado não é confiável e magic bytes não barram o upload, pois a divergência entre extensão e conteúdo é algo que os testes devem detectar.

Após validar, `iniciarAnalise` copia o upload para arquivo temporário, persiste `Arquivo`, cria `AnaliseJob` PENDENTE e inicia o job. Constrói `ContextoAnalise` a partir dos bytes, chama o motor, salva o resultado serializado em `AnaliseJob.resultadoBruto`, envia achados legíveis para IA, persiste relatório e conclui o job. O processamento ainda é síncrono na requisição HTTP. Erros de IO são encapsulados em `ProcessamentoArquivoException`.

No deep scan, o serviço clona repositório com JGit, garante que o caminho canônico do arquivo permaneça dentro do clone, cria `Arquivo` e job associado ao pipeline, executa o mesmo motor e IA e apaga o diretório temporário no `finally`.

### Motor extensível (`analise`)

`ContextoAnalise.de` calcula SHA-256, tamanho e texto ISO-8859-1 (preservando byte a byte), além de oferecer cabeçalho, busca e contagem de marcadores. `MotorAnaliseSeguranca` ordena estratégias por `ordem()` e depois por `id()`, executa todas e reúne achados. Adicionar uma verificação costuma exigir uma nova classe Spring que implemente/estenda `TesteSeguranca`, sem alterar o motor ou `SandboxService`.

`TesteSegurancaTemplate` não executa teste para contexto ausente ou inaplicável. Exceção Runtime de um teste vira achado informativo de severidade BAIXA; isso isola falhas individuais e não aborta a análise completa.

Implementações existentes:

- `TesteReputacaoHash`: compara SHA-256 com `wormless.seguranca.hashes-maliciosos`; correspondência gera CRÍTICA.
- `TesteMarcadoresPdf`: procura marcadores de ação/JavaScript/arquivos embutidos em PDF.
- `TesteDocumentoWord`: inspeciona `.doc`, macros e estruturas suspeitas de documentos/RTF.
- `TesteExecutavelPe`: inspeciona cabeçalho e características de executável PE, seções e sinais de empacotamento/injeção.
- `TesteConteudoZip`: inspeciona entradas, executáveis disfarçados, caminhos Zip Slip e possível zip bomb.
- `TestePolyglotMagicBytes`: detecta conteúdo de outros formatos embutido ou disfarçado, ignorando assinatura correspondente ao formato declarado.
- `TesteEntropia`: heurística estatística de entropia.
- `TesteIndicadoresRede`: IPs em URLs, encurtadores e caminhos SMB.

`Achado` carrega teste, categoria, severidade, técnica MITRE, descrição e evidência. Evidência é normalizada e truncada em 300 caracteres. Ele se serializa em TSV em `resultadoBruto`; `ResultadoAnalise.deResultadoBruto` também mantém compatibilidade com linhas legadas. O resultado geral usa maior severidade; três ou mais achados ALTA/CRÍTICA elevam um nível até CRÍTICA. A flag `ameacaDetectada` começa em severidade MEDIA.

### IA e entidades de ameaça

`AnaliseIAServiceImpl` não chama Gemini sem achados e retorna relatório BAIXA. Havendo achados, solicita JSON com severidade, resumo, ameaça, vulnerabilidade/CVE e remediação. Erro de API ou parse produz relatório ALTA de fallback. Severidade inválida da IA também vira ALTA. Quando há JSON válido, cria `Ameaca`, `Vulnerabilidade`, `Remediacao` e um `IndicadorAmeaca` para cada linha do texto bruto analisado.

`AnaliseJobService` gerencia timestamps/estados, sem validar transições; o fluxo de análise não chama `marcarErro` automaticamente ao falhar. `criarResponse` reconstrói achados do TSV e agrega DTO com achados, descrições, severidade geral e `RelatorioIADTO` obtido do relatório persistido.

### Regras SOC e demais serviços

- `FalsoPositivoService` exige que o usuário relacionado seja `AnalistaSOC`, muda indicador a `FALSO_POSITIVO`, desativa a regra e persiste justificativa/data. Excluir restaura indicador ATIVO e regra ativa, sem preservar o estado anterior da regra.
- `PoliticaBloqueio.avaliar` bloqueia quando severidade do relatório é igual ou maior que o limite pela ordem do enum. A avaliação está disponível por endpoint, mas não participa do fluxo de scan automaticamente.
- `UsuarioWebService` valida nome/email e unicidade do email em criação/atualização.
- `DashboardService` agrega contagens, análises por severidade e dez jobs recentes.
- Services de cadastro/consulta complementam os casos de uso com operações CRUD e consultas por campos.

## 4. Integrações, processamento de entrada e retorno

| Integração | Classes/processamento | Retorno |
|---|---|---|
| Gemini | `AnaliseIAServiceImpl` formula prompt; `GeminiService` tenta modelos configurados, até duas tentativas para falha de rede, 429 ou 5xx; 404 passa ao próximo modelo. `GeminiCliente` chama `generateContent`. | Texto da primeira parte de `GeminiResponse`, interpretado como JSON e convertido em relatório/entidades. Fallback ALTA em erro de chamada ou parse. |
| GitHub Actions OIDC | `DependenciaScanController` exige Bearer; `GitHubActionsOidcService` valida assinatura pelo JWKS do GitHub, issuer, audience, allowlist, repositório/ref/SHA e evento `push`, `pull_request` ou `workflow_dispatch`. | Após autenticação, segue para normalização do SBOM; erros retornam HTTP apropriado. |
| OSV-Scanner | `action.yml` executa scanner pinado no runner, produz SBOM CycloneDX, busca token OIDC e envia SBOM e metadados do commit. | Action imprime sumário; falha build se análise incompleta, resposta inválida ou vulnerabilidade encontrada. A API não clona repo nem consulta OSV. |
| Normalização SBOM | `RepositorioDependencyScannerService` valida CycloneDX, relaciona advisory a componente via `bom-ref`, reúne aliases e sumário e impõe limite de 10 mil itens. | `DependencyScanResponseDTO` com findings, warnings, `analysisComplete` e `vulnerabilitiesFound`; esse endpoint não persiste resultado. |
| Git remoto | `RepositorioScannerService` clona e percorre arquivos para triagem; `SandboxService` clona para deep scan e passa arquivo ao mesmo motor local. | Lista `ArquivoSuspeitoDTO` na triagem ou `AnaliseJobResponseDTO` no deep scan. |
| Sandbox HTTP | `SandboxCliente` descreve POST multipart em `${sandbox.url}/analise`, retorno `String`. | Não encontrei uso desse cliente no fluxo atual; o upload usa o motor local. |
| MySQL | Repositories JPA e Hibernate; schema configurado com `ddl-auto=update`. | Entidades consultadas/persistidas. |

### Segurança e configuração

`AuthController` cria CLIENT com BCrypt e autentica login. `JwtService` assina JWT HMAC com segredo Base64 e inclui email/role; `JwtAuthenticationFilter` popula o principal; `SecurityConfig` aplica regras por rota e CORS. A configuração de upload, DB, JWT, OIDC, Gemini, Sandbox e CORS está em `application.properties`/`docker-compose.yml`.

Pontos de acesso a conferir: `POST /sandbox/analises` está configurado como público, mas associa proprietário somente se houver principal; a consulta de análise exige usuário e propriedade. O endpoint `/dependencias/scan` usa validação OIDC própria além da permissão pública da rota.

## 5. Fluxo dos objetos

### Upload/análise

```mermaid
sequenceDiagram
    actor Cliente
    participant C as SandboxController
    participant S as SandboxService
    participant M as MotorAnaliseSeguranca
    participant T as TesteSeguranca beans
    participant IA as AnaliseIAServiceImpl
    participant G as GeminiService/Gemini
    participant DB as Services/Repositories
    Cliente->>C: multipart arquivo + JWT opcional
    C->>S: upload + proprietário
    S->>S: validar extensão, nome e tamanho
    S->>DB: persistir Arquivo e criar/iniciar AnaliseJob
    S->>M: ContextoAnalise (bytes, SHA-256, metadados)
    M->>T: executar estratégias ordenadas
    T-->>M: List<Achado>
    M-->>S: ResultadoAnalise
    S->>DB: salvar resultadoBruto TSV
    S->>IA: enviar achados legíveis
    opt existem achados
        IA->>G: prompt Gemini
        G-->>IA: JSON textual
        IA->>DB: criar ameaça, CVE, remediação e indicadores
    end
    IA-->>S: RelatorioAmeaca
    S->>DB: salvar relatório e concluir job
    S-->>C: AnaliseJobResponseDTO
    C-->>Cliente: HTTP 201
```

### GitHub Actions / dependências

```mermaid
sequenceDiagram
    actor Runner as GitHub Actions runner
    participant O as OSV-Scanner
    participant C as DependenciaScanController
    participant V as GitHubActionsOidcService
    participant N as RepositorioDependencyScannerService
    Runner->>O: checkout Maven e scan
    O-->>Runner: SBOM CycloneDX
    Runner->>Runner: solicitar token OIDC
    Runner->>C: POST /dependencias/scan + token + SBOM/metadados
    C->>V: validar issuer, audience, repo, ref, SHA e evento
    V-->>C: autorizado
    C->>N: normalizar advisories/componentes
    N-->>C: DependencyScanResponseDTO
    C-->>Runner: findings e flags
    Runner->>Runner: bloquear build se incompleto ou vulnerável
```

### Instância 3 — pipeline CI/CD (diagrama de classes)

O deep scan (`POST /sandbox/repositorio/deep-scan`) vincula o `AnaliseJob` a um `PipelineCICD`. `SandboxService.origemPara` traduz esse vínculo em `OrigemAnalise.PIPELINE`, que é gravada no `ContextoAnalise` e decide duas coisas: os hooks da instância 3 passam a agir (todos checam `vemDePipeline()`) e o veredito usa `VereditoCI`. Os hooks chegam aos testes por injeção em `TesteSegurancaTemplate.registrarHooks`; o motor não os conhece.

```mermaid
classDiagram
    direction TB

    class SandboxController {
        +deepScanRepositorio(RepositorioRequestDTO) ResponseEntity
    }

    class SandboxService {
        -MotorAnaliseSeguranca motorAnaliseSeguranca
        -VereditoCI vereditoCI
        -VereditoSOC vereditoSOC
        +iniciarAnaliseDeRepositorio(String repoUrl, String caminhoArquivo) AnaliseJobResponseDTO
        -origemPara(AnaliseJob) OrigemAnalise
        -estrategiaPara(AnaliseJob) EstrategiaVeredito
        -finalizar(AnaliseJob, ResultadoAnalise) void
    }

    class PipelineCICD {
        <<entity>>
        -Long id
        -String repositorio
    }

    class AnaliseJob {
        <<entity>>
        -Long id
        -StatusJob status
        -String resultadoBruto
        -PipelineCICD pipelineCICD
    }

    class OrigemAnalise {
        <<enumeration>>
        UPLOAD
        PIPELINE
    }

    class ContextoAnalise {
        <<record>>
        +String nomeArquivo
        +String tipoMime
        +String conteudo
        +String sha256
        +OrigemAnalise origem
        +de(nome, mime, bytes, origem)$ ContextoAnalise
        +vemDePipeline() boolean
    }

    class MotorAnaliseSeguranca {
        -List~TesteSeguranca~ testes
        +analisar(ContextoAnalise) ResultadoAnalise
    }

    class TesteSeguranca {
        <<interface>>
        +id() String
        +categoria() CategoriaTeste
        +ordem() int
        +executar(ContextoAnalise) List~Achado~
    }

    class TesteSegurancaTemplate {
        <<abstract>>
        -List~HookTesteSeguranca~ hooks
        +registrarHooks(List~HookTesteSeguranca~) void
        +executar(ContextoAnalise) List~Achado~
        #aplicavel(ContextoAnalise) boolean
        #detectar(ContextoAnalise)* List~Achado~
        #aoFalhar(ContextoAnalise, RuntimeException) Achado
    }

    class TestesConcretos {
        TesteReputacaoHash · TesteMarcadoresPdf
        TesteDocumentoWord · TesteExecutavelPe
        TesteConteudoZip · TesteEntropia
        TestePolyglotMagicBytes · TesteIndicadoresRede
    }

    class HookTesteSeguranca {
        <<interface>>
        +ordem() int
        +deveExecutar(TesteSeguranca, ContextoAnalise) boolean
        +antesDoTeste(TesteSeguranca, ContextoAnalise) void
        +aposTeste(TesteSeguranca, ContextoAnalise, List~Achado~) List~Achado~
    }

    class HookEscopoPipeline {
        <<component · ordem 10>>
        -Set~String~ TESTES_FORA_DO_ESCOPO
        -Set~String~ EXTENSOES_COMPACTADAS
        +deveExecutar(TesteSeguranca, ContextoAnalise) boolean
    }

    class HookCronometroPipeline {
        <<component · ordem 20>>
        -long ORCAMENTO_MS
        -ThreadLocal~Long~ inicio
        +antesDoTeste(TesteSeguranca, ContextoAnalise) void
        +aposTeste(TesteSeguranca, ContextoAnalise, List~Achado~) List~Achado~
    }

    class HookToleranciaZeroPipeline {
        <<component · ordem 100>>
        -Set~CategoriaTeste~ CATEGORIAS_CRITICAS
        +aposTeste(TesteSeguranca, ContextoAnalise, List~Achado~) List~Achado~
        -escalar(Achado) Achado
    }

    class Achado {
        <<record>>
        +String idTeste
        +CategoriaTeste categoria
        +Severidade severidade
        +TecnicaMitre tecnica
        +String descricao
        +String evidencia
    }

    class ResultadoAnalise {
        <<record>>
        +List~Achado~ achados
    }

    class EstrategiaVeredito {
        <<interface>>
        +decidir(List~Achado~) Veredito
    }

    class VereditoCI {
        -Severidade limiar
        +decidir(List~Achado~) Veredito
    }

    class Veredito {
        <<record>>
        +Decisao decisao
        +Severidade severidade
        +String justificativa
        +bloqueado() boolean
    }

    SandboxController --> SandboxService : deep-scan
    SandboxService ..> PipelineCICD : busca ou cria
    SandboxService ..> AnaliseJob : cria e finaliza
    AnaliseJob "*" --> "0..1" PipelineCICD : pipelineCICD
    SandboxService ..> OrigemAnalise : origemPara(job)
    SandboxService ..> ContextoAnalise : cria com origem
    ContextoAnalise --> OrigemAnalise
    SandboxService --> MotorAnaliseSeguranca : analisar
    SandboxService --> VereditoCI : origem PIPELINE
    MotorAnaliseSeguranca o-- "*" TesteSeguranca
    MotorAnaliseSeguranca ..> ResultadoAnalise : produz
    TesteSeguranca <|.. TesteSegurancaTemplate
    TesteSegurancaTemplate <|-- TestesConcretos
    TesteSegurancaTemplate o-- "*" HookTesteSeguranca : injetados pelo Spring
    HookTesteSeguranca <|.. HookEscopoPipeline
    HookTesteSeguranca <|.. HookCronometroPipeline
    HookTesteSeguranca <|.. HookToleranciaZeroPipeline
    HookEscopoPipeline ..> ContextoAnalise : vemDePipeline()
    HookCronometroPipeline ..> ContextoAnalise : vemDePipeline()
    HookToleranciaZeroPipeline ..> ContextoAnalise : vemDePipeline()
    HookToleranciaZeroPipeline ..> Achado : cria escalado
    ResultadoAnalise o-- "*" Achado
    EstrategiaVeredito <|.. VereditoCI
    VereditoCI ..> Veredito : produz
```

Ordem de execução por teste: `aplicavel` → `HookEscopoPipeline.deveExecutar` → `HookCronometroPipeline.antesDoTeste` → `detectar` → `HookCronometroPipeline.aposTeste` → `HookToleranciaZeroPipeline.aposTeste`. Depois de todos os testes, `SandboxService.finalizar` usa `VereditoCI` (limiar `wormless.veredito.ci.limiar`, padrão `ALTA`) para concluir ou rejeitar o job. Diferente das instâncias 1 e 2 (`@ConditionalOnProperty(wormless.instancia)`), os hooks da instância 3 estão sempre registrados e decidem por job.

Modelo persistido em alto nível: `Arquivo -> AnaliseJob -> RelatorioAmeaca -> IndicadorAmeaca -> Ameaca -> (Vulnerabilidade, Remediacao)`. Job pode pertencer a `PipelineCICD` e ter `DependenciaScan`; falso positivo une indicador, regra e analista.

## 6. Endpoints para conhecer

- `/auth/register`, `/auth/login`: cadastro/login.
- `/sandbox/analises`: upload e análise; `/sandbox/analises/{id}` consulta por proprietário.
- `/sandbox/repositorio/triagem`, `/sandbox/repositorio/deep-scan`: triagem superficial e análise completa de arquivo remoto.
- `/dependencias/scan`: integração OIDC da Action; `/dependencias/**`: consultas e CRUD persistente.
- `/me/relatorios`: histórico autenticado; `/dashboard`: métricas agregadas.
- `/relatorios`, `/ameacas`, `/indicadores`, `/vulnerabilidades`, `/remediacoes`: dados de análise.
- `/falsos-positivos`, `/regras-deteccao`, `/politicas-bloqueio`: operação SOC.

Consulte os controllers para verbos e subrotas CRUD restantes.

## 7. Pontos de atenção para o novo dev

1. O README pode ainda descrever comportamento antigo; para análise de arquivo, a fonte de verdade é `analise/` e `SandboxService`.
2. O texto persistido em `resultadoBruto` agora é TSV estruturado; use `ResultadoAnalise.deResultadoBruto` para lê-lo e mantenha compatibilidade com linhas legadas.
3. PDF, DOC, EXE e ZIP são selecionados pela extensão; o conteúdo discordante é intencionalmente analisado como possível polyglot.
4. O motor transforma exceções isoladas de testes em achados BAIXA; isso mantém a análise viva, mas indica lacuna de cobertura no relatório.
5. `SandboxCliente` está declarado, porém sem uso aparente.
6. O job continua síncrono; exceções não atualizam automaticamente o estado para ERRO.
7. Scan de dependências da Action retorna DTO, separado do CRUD JPA de `DependenciaScan`.
8. Parte dos controllers recebe/retorna entidades JPA diretamente; avalie DTOs, serialização de relações LAZY e autorização por recurso antes de ampliar a API.
9. `DataSeeder` cria conta SOC de demonstração com senha fixa `123`; confirmar tratamento para ambientes operacionais.

## Execução

Use [README.md](README.md) para comandos de build e Docker Compose. Verifique também `application.properties` e `docker-compose.yml` para variáveis necessárias no ambiente.
