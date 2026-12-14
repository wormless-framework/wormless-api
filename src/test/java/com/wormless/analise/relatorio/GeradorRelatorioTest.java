package com.wormless.analise.relatorio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wormless.analise.Achado;
import com.wormless.analise.CategoriaTeste;
import com.wormless.analise.ResultadoAnalise;
import com.wormless.analise.mitre.TecnicaMitre;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.RelatorioAmeaca;
import com.wormless.entities.enums.Severidade;
import com.wormless.integrations.gemini.GeminiResponse;
import com.wormless.integrations.gemini.GeminiService;
import com.wormless.services.AmeacaService;
import com.wormless.services.RemediacaoService;
import com.wormless.services.VulnerabilidadeService;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GeradorRelatorioTest {

    private static ResultadoAnalise resultado(Severidade... severidades) {
        List<Achado> achados = new ArrayList<>();
        for (Severidade severidade : severidades) {
            achados.add(new Achado("PDF_MARCADORES", CategoriaTeste.ESTATICA, severidade,
                    TecnicaMitre.T1059_007, "JavaScript embutido", "/JS"));
        }
        return new ResultadoAnalise(achados);
    }

    /** Gerador de teste que registra a ordem dos passos chamados pelo template. */
    private static final class GeradorFake extends GeradorRelatorio {

        final List<String> passos = new ArrayList<>();
        RuntimeException falharEmConsultar;
        boolean devolverNulo;

        @Override
        protected String montarEntrada(ResultadoAnalise resultado) {
            passos.add("montarEntrada");
            return "entrada";
        }

        @Override
        protected String consultar(String entrada) {
            passos.add("consultar:" + entrada);
            if (falharEmConsultar != null) {
                throw falharEmConsultar;
            }
            return "resposta";
        }

        @Override
        protected RelatorioAmeaca interpretar(String resposta, ResultadoAnalise resultado, AnaliseJob job) {
            passos.add("interpretar:" + resposta);
            if (devolverNulo) {
                return null;
            }
            RelatorioAmeaca relatorio = new RelatorioAmeaca();
            relatorio.setSeveridadeGeral(Severidade.MEDIA);
            relatorio.setResumo("ok");
            return relatorio;
        }
    }

    @Nested
    class Template {

        @Test
        void semAchadosNaoConsultaNada() {
            GeradorFake gerador = new GeradorFake();
            AnaliseJob job = new AnaliseJob();

            RelatorioAmeaca relatorio = gerador.gerar(resultado(), job);

            assertThat(gerador.passos).isEmpty();
            assertThat(relatorio.getSeveridadeGeral()).isEqualTo(Severidade.BAIXA);
            assertThat(relatorio.getAnaliseJob()).isSameAs(job);
            assertThat(relatorio.getDataGeracao()).isNotNull();
        }

        @Test
        void resultadoNuloEquivaleASemAchados() {
            assertThat(new GeradorFake().gerar(null, new AnaliseJob()).getSeveridadeGeral())
                    .isEqualTo(Severidade.BAIXA);
        }

        @Test
        void executaOsPassosNaOrdemEVinculaOJob() {
            GeradorFake gerador = new GeradorFake();
            AnaliseJob job = new AnaliseJob();

            RelatorioAmeaca relatorio = gerador.gerar(resultado(Severidade.ALTA), job);

            assertThat(gerador.passos)
                    .containsExactly("montarEntrada", "consultar:entrada", "interpretar:resposta");
            assertThat(relatorio.getResumo()).isEqualTo("ok");
            assertThat(relatorio.getAnaliseJob()).isSameAs(job);
            assertThat(relatorio.getDataGeracao()).isNotNull();
        }

        @Test
        void falhaNaConsultaCaiNoAoFalharPadrao() {
            GeradorFake gerador = new GeradorFake();
            gerador.falharEmConsultar = new IllegalStateException("IA fora do ar");
            AnaliseJob job = new AnaliseJob();

            RelatorioAmeaca relatorio = gerador.gerar(resultado(Severidade.MEDIA), job);

            assertThat(gerador.passos).doesNotContain("interpretar:resposta");
            assertThat(relatorio.getSeveridadeGeral()).isEqualTo(Severidade.ALTA);
            assertThat(relatorio.getResumo()).contains("manualmente");
            assertThat(relatorio.getAnaliseJob()).isSameAs(job);
        }

        @Test
        void relatorioNuloTambemEhFalha() {
            GeradorFake gerador = new GeradorFake();
            gerador.devolverNulo = true;

            assertThat(gerador.gerar(resultado(Severidade.MEDIA), new AnaliseJob()).getSeveridadeGeral())
                    .isEqualTo(Severidade.ALTA);
        }
    }

    @Nested
    class Gemini {

        private final AmeacaService ameacaService = mock(AmeacaService.class);
        private final RemediacaoService remediacaoService = mock(RemediacaoService.class);
        private final VulnerabilidadeService vulnerabilidadeService = mock(VulnerabilidadeService.class);
        private final GeminiService geminiService = mock(GeminiService.class);

        private final GeradorGemini gerador = new GeradorGemini(
                ameacaService, remediacaoService, vulnerabilidadeService, geminiService, new ObjectMapper());

        private void geminiResponde(String texto) {
            GeminiResponse resposta = mock(GeminiResponse.class);
            when(resposta.extrairTexto()).thenReturn(texto);
            when(geminiService.gerar(any())).thenReturn(resposta);
        }

        @Test
        void interpretaOJsonDaIaEMontaAmeacaEIndicadores() {
            when(ameacaService.salvar(any())).thenAnswer(inv -> inv.getArgument(0));
            when(vulnerabilidadeService.salvar(any())).thenAnswer(inv -> inv.getArgument(0));
            when(remediacaoService.salvar(any())).thenAnswer(inv -> inv.getArgument(0));
            geminiResponde("```json\n{\"severidadeGeral\":\"CRITICA\",\"resumo\":\"PDF com JS\","
                    + "\"nomeAmeaca\":\"JS em PDF\",\"tipoAmeaca\":\"Dropper\",\"comoAge\":\"abre e executa\","
                    + "\"cve\":\"N/A\",\"descricaoVuln\":\"x\",\"remediacao\":\"remover\"}\n```");

            RelatorioAmeaca relatorio = gerador.gerar(resultado(Severidade.ALTA, Severidade.MEDIA), new AnaliseJob());

            assertThat(relatorio.getSeveridadeGeral()).isEqualTo(Severidade.CRITICA);
            assertThat(relatorio.getResumo()).isEqualTo("PDF com JS");
            assertThat(relatorio.getIndicadores()).hasSize(2);
            assertThat(relatorio.getIndicadores().get(0).getAmeaca().getNome()).isEqualTo("JS em PDF");
            assertThat(relatorio.getIndicadores().get(0).getAmeaca().getRemediacao().getOrientacao())
                    .isEqualTo("remover");
        }

        @Test
        void jsonInvalidoNaoGravaAmeacaECaiNoPadrao() {
            geminiResponde("não sou JSON {");

            RelatorioAmeaca relatorio = gerador.gerar(resultado(Severidade.MEDIA), new AnaliseJob());

            assertThat(relatorio.getSeveridadeGeral()).isEqualTo(Severidade.ALTA);
            verifyNoInteractions(ameacaService, vulnerabilidadeService, remediacaoService);
        }

        @Test
        void promptDoUploadEhForense() {
            assertThat(gerador.montarEntrada(resultado(Severidade.ALTA)))
                    .contains("analista sênior de SOC")
                    .contains("[ESTATICA] ALTA - [T1059.007] JavaScript embutido");
        }
    }

    @Nested
    class CI {

        private final GeminiService geminiService = mock(GeminiService.class);

        private final GeradorCI gerador = new GeradorCI(
                mock(AmeacaService.class), mock(RemediacaoService.class), mock(VulnerabilidadeService.class),
                geminiService, new ObjectMapper(), achados -> Severidade.MEDIA);

        @Test
        void promptFalaComQuemProgramaENaoComOSoc() {
            assertThat(gerador.montarEntrada(resultado(Severidade.ALTA)))
                    .contains("pipeline de CI/CD")
                    .contains("pull request")
                    .doesNotContain("analista sênior de SOC");
        }

        @Test
        void semIaUsaASeveridadeDaPoliticaEmVezDeAlta() {
            when(geminiService.gerar(any())).thenThrow(new IllegalStateException("timeout"));

            RelatorioAmeaca relatorio = gerador.gerar(resultado(Severidade.MEDIA, Severidade.MEDIA), new AnaliseJob());

            assertThat(relatorio.getSeveridadeGeral()).isEqualTo(Severidade.MEDIA);
            assertThat(relatorio.getResumo())
                    .contains("indisponível no pipeline")
                    .contains("2 achado(s)")
                    .contains("T1059.007");
        }
    }
}
