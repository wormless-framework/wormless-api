package com.wormless.services;

import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.MotorAnaliseSeguranca;
import com.wormless.analise.OrigemAnalise;
import com.wormless.analise.ResultadoAnalise;
import com.wormless.analise.TipoArquivo;
import com.wormless.analise.veredito.EstrategiaVeredito;
import com.wormless.analise.veredito.Veredito;
import com.wormless.analise.veredito.VereditoCI;
import com.wormless.analise.veredito.VereditoSOC;
import com.wormless.dto.request.ArquivoUploadDTO;
import com.wormless.dto.response.AchadoDTO;
import com.wormless.dto.response.AnaliseJobResponseDTO;
import com.wormless.dto.response.RelatorioIADTO;
import com.wormless.entities.Ameaca;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.Arquivo;
import com.wormless.entities.enums.StatusJob;
import com.wormless.exception.ArquivoMuitoGrandeException;
import com.wormless.exception.BusinessException;
import com.wormless.exception.ProcessamentoArquivoException;
import com.wormless.exception.ResourceNotFoundException;
import com.wormless.exception.TipoArquivoNaoSuportadoException;
import com.wormless.entities.RelatorioAmeaca;
import com.wormless.entities.PipelineCICD;
import com.wormless.repository.PipelineCICDRepository;
import com.wormless.security.User;
import com.wormless.repository.AnaliseJobRepository;
import com.wormless.analise.politica.PoliticaSeveridade;
import org.eclipse.jgit.api.errors.GitAPIException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class SandboxService {

    private final ArquivoService arquivoService;
    private final AnaliseJobService analiseJobService;
    private final MotorAnaliseSeguranca motorAnaliseSeguranca;
    private final AnaliseIAService analiseIAService;
    private final RelatorioAmeacaService relatorioAmeacaService;
    private final PipelineCICDRepository pipelineCICDRepository;
    private final AnaliseJobRepository analiseJobRepository;
    private final PoliticaSeveridade politicaSeveridade;

    // Hook 2: o upload manual é triado por um analista; o deep-scan de
    // repositório serve de portão de CI e pode bloquear.
    private final VereditoSOC vereditoSOC;
    private final VereditoCI vereditoCI;

    @Transactional
    public AnaliseJobResponseDTO iniciarAnalise(
            ArquivoUploadDTO uploadDTO, User proprietario) {

        MultipartFile arquivoUpload =
                validarUpload(uploadDTO == null ? null : uploadDTO.getArquivo());

        try {
            Path caminhoTemporario = Files.createTempFile(
                    "wormless-",
                    "-" + arquivoUpload.getOriginalFilename()
            );

            arquivoUpload.transferTo(caminhoTemporario);

            Arquivo arquivo = new Arquivo();
            arquivo.setNomeOriginal(arquivoUpload.getOriginalFilename());
            arquivo.setTamanho(arquivoUpload.getSize());
            arquivo.setTipoMime(arquivoUpload.getContentType());
            arquivo.setCaminhoTemporario(caminhoTemporario.toString());
            arquivo.setDataUpload(LocalDateTime.now());
            arquivo.setProprietario(proprietario);

            Arquivo arquivoSalvo =
                    arquivoService.salvar(arquivo);

            AnaliseJob job = new AnaliseJob();
            job.setArquivo(arquivoSalvo);
            job.setStatus(StatusJob.PENDENTE);
            AnaliseJob jobSalvo = analiseJobService.salvar(job);

            // Coloca a análise em processamento
            analiseJobService.iniciar(jobSalvo.getId());

            // Executa os testes de segurança no conteúdo do arquivo
            ContextoAnalise contexto = ContextoAnalise.de(
                    arquivoUpload.getOriginalFilename(),
                    arquivoUpload.getContentType(),
                    Files.readAllBytes(caminhoTemporario)
            );

            ResultadoAnalise resultado =
                    motorAnaliseSeguranca.analisar(contexto);

            // Guarda um achado por linha
            jobSalvo.setResultadoBruto(
                    resultado.paraResultadoBruto()
            );

            analiseJobService.salvar(jobSalvo);

            // A IA gera o relatório a partir dos achados (hook 3, via facade)
            RelatorioAmeaca relatorio = analiseIAService.analisar(resultado, jobSalvo);

            relatorioAmeacaService.salvar(relatorio);
            finalizar(jobSalvo, resultado);

            return consultarResultado(jobSalvo.getId());

        } catch (IOException e) {
            throw new ProcessamentoArquivoException(
                    "Não foi possível preparar o arquivo para análise.", e
            );
        }
    }

    /**
     * Existência, tipo e tamanho do arquivo enviado, nessa ordem: cada falha
     * tem uma exceção própria, mapeada para o status HTTP correspondente.
     *
     * @return o próprio arquivo, já validado e não nulo
     */
    MultipartFile validarUpload(MultipartFile arquivo) {

        if (arquivo == null) {
            throw new BusinessException(
                    "O arquivo para análise deve ser informado."
            );
        }

        String nome = arquivo.getOriginalFilename();

        if (nome == null || nome.isBlank()) {
            throw new BusinessException(
                    "O arquivo enviado não possui nome."
            );
        }

        if (arquivo.isEmpty()) {
            throw new BusinessException(
                    "O arquivo enviado está vazio."
            );
        }

        if (TipoArquivo.porNome(nome).isEmpty()) {
            throw new TipoArquivoNaoSuportadoException(
                    "Tipo de arquivo não suportado. Envie um arquivo "
                            + TipoArquivo.extensoesAceitas() + "."
            );
        }

        if (arquivo.getSize() > Arquivo.TAMANHO_MAXIMO_BYTES) {
            throw new ArquivoMuitoGrandeException(
                    "O arquivo excede o tamanho máximo de 100 MB."
            );
        }

        return arquivo;
    }

    @Transactional(readOnly = true)
    public AnaliseJobResponseDTO consultarResultado(
            Long analiseId) {

        if (analiseId == null) {
            throw new BusinessException(
                    "O ID da análise deve ser informado."
            );
        }

        AnaliseJob job =
                analiseJobService.buscarPorId(analiseId);

        if (job == null) {
            throw new ResourceNotFoundException(
                    "Análise não encontrada com o ID: "
                            + analiseId
            );
        }

        return criarResponse(job);
    }

    @Transactional(readOnly = true)
    public AnaliseJobResponseDTO consultarResultadoDoUsuario(Long analiseId, Long proprietarioId) {
        if (analiseId == null || proprietarioId == null
                || !analiseJobRepository.existsByIdAndArquivoProprietarioId(analiseId, proprietarioId)) {
            throw new ResourceNotFoundException("Análise não encontrada.");
        }
        return consultarResultado(analiseId);
    }

    /**
     * Deep-scan de um arquivo do repositório. {@code referencia} escolhe a
     * branch ou ref a analisar (ex.: {@code refs/pull/12/head}); vazia, usa a
     * branch padrão.
     */
    @Transactional
    public AnaliseJobResponseDTO iniciarAnaliseDeRepositorio(
            String repoUrl, String caminhoArquivo, String referencia, User proprietario) {
        if (repoUrl == null || repoUrl.isBlank() || caminhoArquivo == null || caminhoArquivo.isBlank()) {
            throw new BusinessException("A URL do repositório e o caminho do arquivo são obrigatórios.");
        }
        java.nio.file.Path diretorioTemp = null;
        try {
            diretorioTemp = java.nio.file.Files.createTempDirectory("wormless-deepscan-");
            
            String commit = ClonadorGit.clonar(repoUrl, referencia, diretorioTemp.toFile());
            log.info("Deep-scan de {} no commit {}", caminhoArquivo, commit);

            java.nio.file.Path raizRepositorio = diretorioTemp.toRealPath();
            java.nio.file.Path arquivoFisico = diretorioTemp.resolve(caminhoArquivo).toRealPath();
            if (!arquivoFisico.startsWith(raizRepositorio)
                    || !java.nio.file.Files.isRegularFile(arquivoFisico)) {
                throw new ResourceNotFoundException("Ficheiro não encontrado no repositório clonado.");
            }

            Arquivo arquivo = new Arquivo();
            java.nio.file.Path nomeArquivo = arquivoFisico.getFileName();
            if (nomeArquivo == null) {
                throw new BusinessException("O caminho informado não é um arquivo válido.");
            }
            arquivo.setNomeOriginal(nomeArquivo.toString());
            arquivo.setTamanho(java.nio.file.Files.size(arquivoFisico));
            arquivo.setTipoMime("application/octet-stream");
            arquivo.setCaminhoTemporario(arquivoFisico.toString());
            arquivo.setDataUpload(java.time.LocalDateTime.now());
            // Sem dono, as consultas por proprietário não encontram o job
            arquivo.setProprietario(proprietario);
            Arquivo arquivoSalvo = arquivoService.salvar(arquivo);

            PipelineCICD pipeline = pipelineCICDRepository.findByRepositorio(repoUrl)
                    .orElseGet(() -> {
                        PipelineCICD novo = new PipelineCICD();
                        novo.setRepositorio(repoUrl);
                        return pipelineCICDRepository.save(novo);
                    });

            AnaliseJob job = new AnaliseJob();
            job.setArquivo(arquivoSalvo);
            job.setPipelineCICD(pipeline); // Vincula o repositório à análise
            job.setStatus(StatusJob.PENDENTE);
            AnaliseJob jobSalvo = analiseJobService.salvar(job);

            analiseJobService.iniciar(jobSalvo.getId());
            
            // Lê os bytes do ficheiro físico clonado e cria o contexto
            byte[] bytes = java.nio.file.Files.readAllBytes(arquivoFisico);
            // Mesma regra de origem do veredito: job com pipeline ativa os hooks da instância pipeline
            ContextoAnalise contexto = ContextoAnalise.de(
                    arquivoSalvo.getNomeOriginal(),
                    arquivoSalvo.getTipoMime(),
                    bytes,
                    origemPara(jobSalvo)
            );

            // Executa a mesma esteira de testes estáticos do upload
            ResultadoAnalise resultado = motorAnaliseSeguranca.analisar(contexto);
            
            // Guarda os achados estruturados (TSV) no job
            jobSalvo.setResultadoBruto(resultado.paraResultadoBruto());
            analiseJobService.salvar(jobSalvo);

            // A IA gera o relatório a partir dos achados (hook 3, via facade)
            RelatorioAmeaca relatorio = analiseIAService.analisar(resultado, jobSalvo);
            relatorioAmeacaService.salvar(relatorio);

            finalizar(jobSalvo, resultado);

            return consultarResultado(jobSalvo.getId());

        } catch (NoSuchFileException e) {
            throw new ResourceNotFoundException("Ficheiro não encontrado no repositório clonado.");
        } catch (GitAPIException e) {
            throw new BusinessException(
                    "Não foi possível clonar o repositório: " + e.getMessage());
        } catch (IOException e) {
            throw new ProcessamentoArquivoException(
                    "Falha ao ler o ficheiro do repositório.", e);
        } finally {
            if (diretorioTemp != null) {
                try {
                    org.springframework.util.FileSystemUtils.deleteRecursively(diretorioTemp);
                } catch (IOException ignored) {
                    // Ignora falha de limpeza do diretório temporário.
                }
            }
        }
    }

    /**
     * Estratégia de veredito do job. Jobs vinculados a um pipeline vieram do
     * deep-scan de repositório; os demais, do upload manual.
     */
    private EstrategiaVeredito estrategiaPara(AnaliseJob job) {
        return origemPara(job) == OrigemAnalise.PIPELINE ? vereditoCI : vereditoSOC;
    }

    /** Jobs vinculados a um pipeline são de origem PIPELINE; os demais, UPLOAD. */
    private static OrigemAnalise origemPara(AnaliseJob job) {
        return job.getPipelineCICD() != null ? OrigemAnalise.PIPELINE : OrigemAnalise.UPLOAD;
    }

    /** Encerra o job conforme o veredito: bloqueio rejeita, o resto conclui. */
    private void finalizar(AnaliseJob job, ResultadoAnalise resultado) {

        Veredito veredito = estrategiaPara(job).decidir(resultado.achados());

        if (veredito.bloqueado()) {
            analiseJobService.rejeitar(job.getId());
        } else {
            analiseJobService.concluir(job.getId());
        }
    }

    private AnaliseJobResponseDTO criarResponse(
            AnaliseJob job) {

        String resumo;

        ResultadoAnalise resultado =
                ResultadoAnalise.deResultadoBruto(job.getResultadoBruto());

        // Só há veredito para análises encerradas; antes disso a lista vazia
        // de achados seria lida, erroneamente, como "aprovado".
        boolean encerrada = job.getStatus() == StatusJob.CONCLUIDO
                || job.getStatus() == StatusJob.REJEITADO;

        Veredito veredito = encerrada
                ? estrategiaPara(job).decidir(resultado.achados())
                : null;

        List<AchadoDTO> achados = resultado.achados().stream()
                .map(achado -> new AchadoDTO(
                        achado.idTeste(),
                        achado.categoria().name(),
                        achado.severidade().name(),
                        achado.tecnica() == null ? null : achado.tecnica().getId(),
                        achado.descricao(),
                        achado.evidencia()
                ))
                .toList();

        switch (job.getStatus()) {

            case PENDENTE:
                resumo = "Análise aguardando processamento.";
                break;

            case EM_PROCESSAMENTO:
                resumo = "Análise em processamento.";
                break;

            case CONCLUIDO:
                resumo = "Análise concluída.";
                break;

            case ERRO:
                resumo = "Ocorreu um erro durante a análise.";
                break;

            case REJEITADO:
                resumo = "Análise concluída: arquivo bloqueado pelo veredito.";
                break;

            default:
                resumo = "Status da análise não identificado.";
        }

        return new AnaliseJobResponseDTO(
                job.getId(),
                job.getStatus().name(),
                veredito != null && veredito.ameacaDetectada(),
                resultado.severidadeGeral(politicaSeveridade),
                veredito == null ? null : veredito.decisao().name(),
                veredito == null ? null : veredito.justificativa(),
                resumo,
                resultado.descricoes(),
                achados,
                criarRelatorioIA(job.getId())
        );
    }

    /** Relatório da IA gravado para a análise, ou {@code null} se não houver. */
    private RelatorioIADTO criarRelatorioIA(Long analiseId) {

        List<RelatorioAmeaca> relatorios =
                relatorioAmeacaService.listarPorAnaliseId(analiseId);

        if (relatorios.isEmpty()) {
            return null;
        }

        RelatorioAmeaca relatorio = relatorios.get(0);

        Ameaca ameaca = relatorio.getIndicadores().isEmpty()
                ? null
                : relatorio.getIndicadores().get(0).getAmeaca();

        if (ameaca == null) {
            return new RelatorioIADTO(
                    nome(relatorio.getSeveridadeGeral()), relatorio.getResumo(),
                    null, null, null, null, null, null);
        }

        var vulnerabilidade = ameaca.getVulnerabilidades().isEmpty()
                ? null
                : ameaca.getVulnerabilidades().get(0);

        return new RelatorioIADTO(
                nome(relatorio.getSeveridadeGeral()),
                relatorio.getResumo(),
                ameaca.getNome(),
                ameaca.getTipo(),
                ameaca.getComoAge(),
                vulnerabilidade == null ? null : vulnerabilidade.getCve(),
                vulnerabilidade == null ? null : vulnerabilidade.getDescricao(),
                ameaca.getRemediacao() == null ? null : ameaca.getRemediacao().getOrientacao()
        );
    }

    private static String nome(Enum<?> valor) {
        return valor == null ? null : valor.name();
    }
}
