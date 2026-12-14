package com.wormless.analise.relatorio;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wormless.analise.ResultadoAnalise;
import com.wormless.entities.Ameaca;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.IndicadorAmeaca;
import com.wormless.entities.RelatorioAmeaca;
import com.wormless.entities.Remediacao;
import com.wormless.entities.Vulnerabilidade;
import com.wormless.entities.enums.Severidade;
import com.wormless.entities.enums.StatusIndicador;
import com.wormless.integrations.gemini.GeminiRequest;
import com.wormless.integrations.gemini.GeminiService;
import com.wormless.services.AmeacaService;
import com.wormless.services.RemediacaoService;
import com.wormless.services.VulnerabilidadeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Relatório forense do upload manual: o Gemini lê os achados e devolve um
 * JSON com resumo, ameaça, vulnerabilidade e remediação.
 *
 * <p>É {@link Primary} porque {@link GeradorCI} o estende: quem injeta
 * {@code GeradorGemini} recebe esta classe, não a subclasse.</p>
 */
@Primary
@Component
public class GeradorGemini extends GeradorRelatorio {

    private static final Logger LOG = LoggerFactory.getLogger(GeradorGemini.class);

    /** Formato de resposta pedido à IA; {@link #interpretar} depende dessas chaves. */
    protected static final String FORMATO_RESPOSTA = String.join(
            System.lineSeparator(),
            "Com base nisto, age como uma API e devolve APENAS um JSON válido. Não utilizes formatação ",
            "Markdown (como ```json).",
            "O JSON deve ter exatamente estas chaves:",
            "\"severidadeGeral\": (deve ser BAIXA, MEDIA, ALTA ou CRITICA),",
            "\"resumo\": \"Um resumo executivo da ameaça e do seu impacto potencial\",",
            "\"nomeAmeaca\": \"Nome técnico da ameaça detetada\",",
            "\"tipoAmeaca\": \"Família ou tipo (ex: Malware, Phishing, Dropper)\",",
            "\"comoAge\": \"Explicação técnica detalhada de como o atacante exploraria isto\",",
            "\"cve\": \"Código CVE provável ou 'N/A' se for falha arquitetural\",",
            "\"descricaoVuln\": \"Explicação da vulnerabilidade\",",
            "\"remediacao\": \"Passos técnicos detalhados e enumerados para resolver a ameaça\""
    );

    private final AmeacaService ameacaService;
    private final RemediacaoService remediacaoService;
    private final VulnerabilidadeService vulnerabilidadeService;
    private final GeminiService geminiService;
    private final ObjectMapper objectMapper;

    public GeradorGemini(
            AmeacaService ameacaService,
            RemediacaoService remediacaoService,
            VulnerabilidadeService vulnerabilidadeService,
            GeminiService geminiService,
            ObjectMapper objectMapper) {
        this.ameacaService = ameacaService;
        this.remediacaoService = remediacaoService;
        this.vulnerabilidadeService = vulnerabilidadeService;
        this.geminiService = geminiService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected String montarEntrada(ResultadoAnalise resultado) {
        return String.join(
                System.lineSeparator(),
                "És um analista sênior de SOC e especialista forense. Analisa o seguinte log",
                "detetado numa Sandbox estática de um ficheiro (PDF, DOC, EXE ou ZIP):",
                "",
                achadosEmTexto(resultado),
                "",
                FORMATO_RESPOSTA
        );
    }

    @Override
    protected String consultar(String entrada) {
        GeminiRequest request = new GeminiRequest(List.of(
                new GeminiRequest.Content(List.of(new GeminiRequest.Part(entrada)))
        ));
        return geminiService.gerar(request).extrairTexto();
    }

    @Override
    protected RelatorioAmeaca interpretar(
            String resposta, ResultadoAnalise resultado, AnaliseJob job) {

        // Lê o JSON antes de gravar qualquer coisa: resposta inválida não deixa
        // ameaça órfã no banco.
        JsonNode ia = lerJson(resposta);

        RelatorioAmeaca relatorio = new RelatorioAmeaca();
        relatorio.setSeveridadeGeral(parseSeveridade(ia.path("severidadeGeral").asText()));
        relatorio.setResumo(ia.path("resumo").asText());

        Ameaca ameaca = new Ameaca();
        ameaca.setNome(ia.path("nomeAmeaca").asText());
        ameaca.setTipo(ia.path("tipoAmeaca").asText());
        ameaca.setComoAge(ia.path("comoAge").asText());
        ameaca.setSeveridade(relatorio.getSeveridadeGeral());
        Ameaca ameacaSalva = ameacaService.salvar(ameaca);

        Vulnerabilidade vulnerabilidade = new Vulnerabilidade();
        vulnerabilidade.setCve(ia.path("cve").asText());
        vulnerabilidade.setDescricao(ia.path("descricaoVuln").asText());
        vulnerabilidade.setAmeaca(ameacaSalva);
        ameacaSalva.getVulnerabilidades().add(vulnerabilidadeService.salvar(vulnerabilidade));

        Remediacao remediacao = new Remediacao();
        remediacao.setOrientacao(ia.path("remediacao").asText());
        remediacao.setAmeaca(ameacaSalva);
        ameacaSalva.setRemediacao(remediacaoService.salvar(remediacao));

        String[] linhas = achadosEmTexto(resultado).split("\n");
        for (int i = 0; i < linhas.length; i++) {
            IndicadorAmeaca indicador = new IndicadorAmeaca();
            indicador.setTrechoArquivo(linhas[i]);
            indicador.setLinhaOcorrencia(i + 1);
            indicador.setDescricaoComportamento(
                    "Identificado pela IA como vetor ofensivo associado a: " + ameaca.getNome());
            indicador.setStatus(StatusIndicador.ATIVO);
            indicador.setAmeaca(ameacaSalva);
            indicador.setRelatorioAmeaca(relatorio);
            relatorio.getIndicadores().add(indicador);
        }

        return relatorio;
    }

    private JsonNode lerJson(String resposta) {
        String json = resposta == null ? "" : resposta
                .replace("```json", "")
                .replace("```", "")
                .trim();
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("A IA não devolveu um JSON válido.", e);
        }
    }

    private Severidade parseSeveridade(String valor) {
        try {
            return Severidade.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            LOG.warn("Severidade inválida devolvida pela IA: '{}'. Usando ALTA por segurança.", valor);
            return Severidade.ALTA;
        }
    }
}
