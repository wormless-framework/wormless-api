package com.wormless.services;

import com.wormless.analise.ResultadoAnalise;
import com.wormless.analise.relatorio.GeradorCI;
import com.wormless.analise.relatorio.GeradorGemini;
import com.wormless.analise.relatorio.GeradorRelatorio;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.RelatorioAmeaca;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Escolhe o gerador do hook 3 e delega a ele toda a geração do relatório.
 *
 * <p>O relatório do upload manual é forense, para o analista
 * ({@link GeradorGemini}); o do deep-scan de repositório fala com quem
 * programa e não fica sem relatório se a IA falhar ({@link GeradorCI}).</p>
 */
@Service
@RequiredArgsConstructor
public class AnaliseIAServiceImpl implements AnaliseIAService {

    private final GeradorGemini geradorGemini;
    private final GeradorCI geradorCI;

    @Override
    public RelatorioAmeaca analisar(ResultadoAnalise resultado, AnaliseJob analiseJob) {
        return geradorPara(analiseJob).gerar(resultado, analiseJob);
    }

    /**
     * Mesma regra de origem do veredito: jobs vinculados a um pipeline vieram
     * do deep-scan; os demais, do upload manual.
     */
    private GeradorRelatorio geradorPara(AnaliseJob job) {
        return job != null && job.getPipelineCICD() != null ? geradorCI : geradorGemini;
    }
}
