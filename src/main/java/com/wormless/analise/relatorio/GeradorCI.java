package com.wormless.analise.relatorio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wormless.analise.ResultadoAnalise;
import com.wormless.analise.politica.PoliticaSeveridade;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.RelatorioAmeaca;
import com.wormless.entities.enums.Severidade;
import com.wormless.integrations.gemini.GeminiService;
import com.wormless.services.AmeacaService;
import com.wormless.services.RemediacaoService;
import com.wormless.services.VulnerabilidadeService;
import org.springframework.stereotype.Component;

/**
 * Relatório do deep-scan de repositório (instância CI/CD).
 *
 * <p>Reaproveita a consulta ao Gemini e a leitura do JSON do
 * {@link GeradorGemini} e muda dois passos do template:</p>
 *
 * <ul>
 *   <li>{@link #montarEntrada}: o prompt fala com quem programa e pede
 *       remediação no repositório;</li>
 *   <li>{@link #aoFalhar}: o pipeline não pode esperar um analista, então,
 *       sem a IA, o relatório usa a severidade que a {@link PoliticaSeveridade}
 *       ativa calcula a partir dos achados.</li>
 * </ul>
 */
@Component
public class GeradorCI extends GeradorGemini {

    private final PoliticaSeveridade politicaSeveridade;

    public GeradorCI(
            AmeacaService ameacaService,
            RemediacaoService remediacaoService,
            VulnerabilidadeService vulnerabilidadeService,
            GeminiService geminiService,
            ObjectMapper objectMapper,
            PoliticaSeveridade politicaSeveridade) {
        super(ameacaService, remediacaoService, vulnerabilidadeService, geminiService, objectMapper);
        this.politicaSeveridade = politicaSeveridade;
    }

    @Override
    protected String montarEntrada(ResultadoAnalise resultado) {
        return String.join(
                System.lineSeparator(),
                "És um engenheiro de segurança de aplicações. O ficheiro abaixo faz parte de um",
                "repositório analisado num pipeline de CI/CD, e o resultado decide se o merge é bloqueado.",
                "Escreve para o programador que abriu o pull request: direto e sem jargão de SOC.",
                "Na remediação, indica o que alterar no repositório (remover ou substituir o ficheiro,",
                "atualizar a dependência, revogar e rodar segredos expostos).",
                "",
                "Achados da análise estática:",
                achadosEmTexto(resultado),
                "",
                FORMATO_RESPOSTA
        );
    }

    @Override
    protected RelatorioAmeaca aoFalhar(
            RuntimeException erro, ResultadoAnalise resultado, AnaliseJob job) {

        Severidade severidade = resultado.severidadeGeral(politicaSeveridade);
        String tecnicas = resultado.tecnicasMitre().isEmpty()
                ? "nenhuma"
                : String.join(", ", resultado.tecnicasMitre());

        RelatorioAmeaca relatorio = new RelatorioAmeaca();
        relatorio.setSeveridadeGeral(severidade);
        relatorio.setResumo("Relatório da IA indisponível no pipeline. Severidade calculada pelos achados: "
                + severidade + " (" + resultado.achados().size() + " achado(s); técnicas MITRE: "
                + tecnicas + ").");
        return relatorio;
    }
}
