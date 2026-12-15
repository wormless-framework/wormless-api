package com.wormless.instancias;

import com.wormless.analise.Achado;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.MotorAnaliseSeguranca;
import com.wormless.analise.OrigemAnalise;
import com.wormless.analise.ResultadoAnalise;
import com.wormless.analise.TesteSeguranca;
import com.wormless.analise.TesteSegurancaTemplate;
import com.wormless.analise.testes.TesteEntropia;
import com.wormless.analise.testes.TesteExecutavelPe;
import com.wormless.analise.testes.TesteIndicadoresRede;
import com.wormless.analise.veredito.Decisao;
import com.wormless.analise.veredito.VereditoCI;
import com.wormless.analise.veredito.VereditoSOC;
import com.wormless.analise.politica.PoliticaEscalonamento;
import com.wormless.entities.enums.Severidade;
import com.wormless.instancias.instancia1.HookAuditoriaUploadWeb;
import com.wormless.instancias.instancia1.HookOcultarRuidoWeb;
import com.wormless.instancias.instancia1.HookOrientacaoUsuarioWeb;
import com.wormless.instancias.instancia3.HookCronometroPipeline;
import com.wormless.instancias.instancia3.HookEscopoPipeline;
import com.wormless.instancias.instancia3.HookToleranciaZeroPipeline;
import com.wormless.instancias.instancia2.HookAnexoExecutavelEmail;
import com.wormless.instancias.instancia2.HookPrioridadePhishingEmail;
import com.wormless.instancias.instancia2.HookQuarentenaEmail;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class InstanciasHookTest {

    /** Documento com URL de IP direto e link encurtado: dois achados ALTA de rede. */
    private static final byte[] DOCUMENTO_COM_LINKS =
            "texto http://10.0.0.1/x e https://bit.ly/abc".getBytes(StandardCharsets.ISO_8859_1);

    private static final byte[] EXECUTAVEL =
            "MZ\u0090\u0000 conteudo".getBytes(StandardCharsets.ISO_8859_1);

    private static ResultadoAnalise analisar(String nome, byte[] bytes, List<HookTesteSeguranca> hooks) {
        return analisar(nome, bytes, hooks, OrigemAnalise.UPLOAD);
    }

    private static ResultadoAnalise analisar(String nome, byte[] bytes, List<HookTesteSeguranca> hooks,
                                             OrigemAnalise origem) {
        List<TesteSegurancaTemplate> testes =
                List.of(new TesteIndicadoresRede(), new TesteEntropia(), new TesteExecutavelPe());
        // O Spring injeta os hooks no template de cada teste; aqui fazemos isso à mão.
        testes.forEach(teste -> teste.registrarHooks(hooks));
        return new MotorAnaliseSeguranca(List.<TesteSeguranca>copyOf(testes)).analisar(ContextoAnalise.de(nome, null, bytes, origem));
    }

    @Nested
    class FrameworkPuro {

        @Test
        void mantemAchadosOriginais() {
            assertThat(analisar("a.pdf", DOCUMENTO_COM_LINKS, List.of()).achados())
                    .extracting(Achado::severidade)
                    .containsOnly(Severidade.ALTA);
        }
    }

    @Nested
    class Web {

        private final List<HookTesteSeguranca> hooks = List.of(
                new HookAuditoriaUploadWeb(), new HookOcultarRuidoWeb(), new HookOrientacaoUsuarioWeb());

        @Test
        void acrescentaOrientacaoAosAchadosGraves() {
            assertThat(analisar("a.pdf", DOCUMENTO_COM_LINKS, hooks).achados())
                    .isNotEmpty()
                    .allSatisfy(achado -> assertThat(achado.descricao()).contains("O que fazer"));
        }

        @Test
        void naoExibeAchadosDeSeveridadeBaixa() {
            assertThat(new HookOcultarRuidoWeb().aposTeste(null, null, List.of(
                    new Achado("X", null, Severidade.BAIXA, null, "", ""))))
                    .isEmpty();
        }
    }

    @Nested
    class Pipeline {

        private final List<HookTesteSeguranca> hooks = List.of(
                new HookEscopoPipeline(), new HookCronometroPipeline(), new HookToleranciaZeroPipeline());

        @Test
        void achadosDeRedeSobemUmNivel() {
            assertThat(analisar("a.pdf", DOCUMENTO_COM_LINKS, hooks, OrigemAnalise.PIPELINE).achados())
                    .extracting(Achado::severidade)
                    .containsOnly(Severidade.CRITICA);
        }

        @Test
        void uploadManualNaoEAfetadoPelosHooksDePipeline() {
            assertThat(analisar("a.pdf", DOCUMENTO_COM_LINKS, hooks, OrigemAnalise.UPLOAD).achados())
                    .extracting(Achado::severidade)
                    .containsOnly(Severidade.ALTA);

            assertThat(new HookEscopoPipeline().deveExecutar(new TesteEntropia(),
                    ContextoAnalise.de("build.zip", null, EXECUTAVEL, OrigemAnalise.UPLOAD))).isTrue();
        }

        @Test
        void naoRodaEntropiaEmArtefatoCompactado() {
            TesteSeguranca entropia = new TesteEntropia();

            assertThat(new HookEscopoPipeline().deveExecutar(entropia,
                    ContextoAnalise.de("build.zip", null, EXECUTAVEL, OrigemAnalise.PIPELINE))).isFalse();
            assertThat(new HookEscopoPipeline().deveExecutar(entropia,
                    ContextoAnalise.de("app.exe", null, EXECUTAVEL, OrigemAnalise.PIPELINE))).isTrue();
        }

        @Test
        void achadoEscaladoPassaABloquearNoVereditoCI() {
            // Executável com cabeçalho PE corrompido: o framework puro gera MEDIA (ESTRUTURAL).
            ResultadoAnalise puro = analisar("app.exe", EXECUTAVEL, List.of());
            ResultadoAnalise pipeline = analisar("app.exe", EXECUTAVEL, hooks, OrigemAnalise.PIPELINE);

            VereditoCI vereditoCI = new VereditoCI(Severidade.ALTA, new PoliticaEscalonamento());

            assertThat(vereditoCI.decidir(puro.achados()).decisao()).isEqualTo(Decisao.APROVADO);
            assertThat(vereditoCI.decidir(pipeline.achados()).decisao()).isEqualTo(Decisao.BLOQUEADO);
        }
    }

    @Nested
    class Email {

        private final List<HookTesteSeguranca> hooks = List.of(
                new HookPrioridadePhishingEmail(), new HookAnexoExecutavelEmail(), new HookQuarentenaEmail());

        @Test
        void indicadoresDeRedeViramCriticos() {
            assertThat(analisar("a.pdf", DOCUMENTO_COM_LINKS, hooks).achados())
                    .extracting(Achado::severidade)
                    .containsOnly(Severidade.CRITICA);
        }

        @Test
        void executavelAnexadoGeraAchadoDePolitica() {
            ResultadoAnalise resultado = analisar("fatura.exe", EXECUTAVEL, hooks);

            assertThat(resultado.achados())
                    .extracting(Achado::idTeste)
                    .containsOnlyOnce("EMAIL_POLITICA_EXE");
            assertThat(new VereditoSOC(new PoliticaEscalonamento())
                    .decidir(resultado.achados())
                    .decisao())
                    .isEqualTo(Decisao.REVISAR);
        }
    }
}
