package com.wormless.services;

import com.wormless.analise.ResultadoAnalise;
import com.wormless.analise.relatorio.GeradorCI;
import com.wormless.analise.relatorio.GeradorGemini;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.PipelineCICD;
import com.wormless.entities.RelatorioAmeaca;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AnaliseIAServiceImplTest {

    private final GeradorGemini geradorGemini = mock(GeradorGemini.class);
    private final GeradorCI geradorCI = mock(GeradorCI.class);
    private final AnaliseIAService facade = new AnaliseIAServiceImpl(geradorGemini, geradorCI);

    private final ResultadoAnalise resultado = ResultadoAnalise.vazio();

    @Test
    void uploadManualUsaOGeradorGemini() {
        AnaliseJob job = new AnaliseJob();
        RelatorioAmeaca esperado = new RelatorioAmeaca();
        when(geradorGemini.gerar(resultado, job)).thenReturn(esperado);

        assertThat(facade.analisar(resultado, job)).isSameAs(esperado);
        verifyNoInteractions(geradorCI);
    }

    @Test
    void deepScanDeRepositorioUsaOGeradorCI() {
        AnaliseJob job = new AnaliseJob();
        job.setPipelineCICD(new PipelineCICD());
        RelatorioAmeaca esperado = new RelatorioAmeaca();
        when(geradorCI.gerar(resultado, job)).thenReturn(esperado);

        assertThat(facade.analisar(resultado, job)).isSameAs(esperado);
        verifyNoInteractions(geradorGemini);
    }
}
