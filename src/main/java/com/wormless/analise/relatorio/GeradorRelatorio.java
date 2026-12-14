package com.wormless.analise.relatorio;

import com.wormless.analise.ResultadoAnalise;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.RelatorioAmeaca;
import com.wormless.entities.enums.Severidade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;

/**
 * Hook 3: geração do relatório de uma análise, no padrão Template Method.
 *
 * <p>{@link #gerar(ResultadoAnalise, AnaliseJob)} é final e fixa a sequência
 * que todo gerador segue:</p>
 *
 * <ol>
 *   <li>sem achados, devolve um relatório BAIXA sem consultar nada;</li>
 *   <li>{@link #montarEntrada(ResultadoAnalise)}: o que será enviado;</li>
 *   <li>{@link #consultar(String)}: quem responde (uma IA, um serviço...);</li>
 *   <li>{@link #interpretar(String, ResultadoAnalise, AnaliseJob)}: como a
 *       resposta vira um {@link RelatorioAmeaca};</li>
 *   <li>qualquer falha nos passos 2 a 4 é entregue a
 *       {@link #aoFalhar(RuntimeException, ResultadoAnalise, AnaliseJob)};</li>
 *   <li>o relatório é sempre vinculado ao job e datado.</li>
 * </ol>
 *
 * <p>Assim, a análise nunca termina sem relatório, mesmo que a consulta falhe,
 * e cada instância do framework escolhe apenas os passos que variam.</p>
 */
public abstract class GeradorRelatorio {

    private static final Logger LOG = LoggerFactory.getLogger(GeradorRelatorio.class);

    public final RelatorioAmeaca gerar(ResultadoAnalise resultado, AnaliseJob job) {

        if (resultado == null || resultado.achados().isEmpty()) {
            return vincular(semAchados(), job);
        }

        RelatorioAmeaca relatorio;

        try {
            String entrada = montarEntrada(resultado);
            String resposta = consultar(entrada);
            relatorio = interpretar(resposta, resultado, job);

            if (relatorio == null) {
                throw new IllegalStateException("O gerador não produziu um relatório.");
            }

        } catch (RuntimeException e) {
            LOG.error("Falha ao gerar o relatório com {}: {}",
                    getClass().getSimpleName(), e.getMessage(), e);
            relatorio = aoFalhar(e, resultado, job);
        }

        return vincular(relatorio, job);
    }

    /** Passo obrigatório: a entrada enviada a quem gera o relatório. */
    protected abstract String montarEntrada(ResultadoAnalise resultado);

    /** Passo obrigatório: obtém a resposta para a entrada montada. */
    protected abstract String consultar(String entrada);

    /** Passo obrigatório: transforma a resposta em relatório. */
    protected abstract RelatorioAmeaca interpretar(
            String resposta, ResultadoAnalise resultado, AnaliseJob job);

    /**
     * Gancho opcional: relatório quando a geração falha. O padrão é
     * conservador: severidade ALTA e pedido de revisão manual.
     */
    protected RelatorioAmeaca aoFalhar(
            RuntimeException erro, ResultadoAnalise resultado, AnaliseJob job) {

        RelatorioAmeaca relatorio = new RelatorioAmeaca();
        relatorio.setSeveridadeGeral(Severidade.ALTA);
        relatorio.setResumo("Ameaça detetada na Sandbox, mas falha ao processar análise detalhada via IA. "
                + "Reveja o ficheiro manualmente.");
        return relatorio;
    }

    /** Um achado por linha, com categoria e severidade, legível por pessoas e pela IA. */
    protected static String achadosEmTexto(ResultadoAnalise resultado) {
        return String.join("\n", resultado.achados().stream()
                .map(achado -> "[" + achado.categoria() + "] "
                        + achado.severidade() + " - " + achado.paraTexto())
                .toList());
    }

    private static RelatorioAmeaca semAchados() {
        RelatorioAmeaca relatorio = new RelatorioAmeaca();
        relatorio.setSeveridadeGeral(Severidade.BAIXA);
        relatorio.setResumo("A análise estática não detetou anomalias. "
                + "Nenhuma verificação de IA foi necessária.");
        return relatorio;
    }

    private static RelatorioAmeaca vincular(RelatorioAmeaca relatorio, AnaliseJob job) {
        relatorio.setAnaliseJob(job);
        relatorio.setDataGeracao(LocalDateTime.now());
        return relatorio;
    }
}
