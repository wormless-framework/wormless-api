package com.wormless.analise.veredito;

import com.wormless.analise.Achado;
import com.wormless.analise.CategoriaTeste;
import com.wormless.analise.politica.PoliticaEscalonamento;
import com.wormless.analise.politica.PoliticaSeveridade;
import com.wormless.entities.enums.Severidade;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EstrategiaVereditoTest {

    private final PoliticaSeveridade politicaPadrao = new PoliticaEscalonamento();

    private static Achado achado(Severidade severidade) {
        return new Achado("T", CategoriaTeste.values()[0], severidade, null, "descricao", "evidencia");
    }

    @Nested
    class SOC {

        private final EstrategiaVeredito estrategia = new VereditoSOC(politicaPadrao);

        @Test
        void semAchadosAprova() {
            Veredito veredito = estrategia.decidir(List.of());

            assertThat(veredito.decisao()).isEqualTo(Decisao.APROVADO);
            assertThat(veredito.ameacaDetectada()).isFalse();
        }

        @Test
        void severidadeBaixaAprova() {
            assertThat(estrategia.decidir(List.of(achado(Severidade.BAIXA))).decisao())
                    .isEqualTo(Decisao.APROVADO);
        }

        @Test
        void aPartirDeMediaEncaminhaParaRevisao() {
            assertThat(estrategia.decidir(List.of(achado(Severidade.MEDIA))).decisao())
                    .isEqualTo(Decisao.REVISAR);
        }

        @Test
        void nuncaBloqueia() {
            Veredito veredito = estrategia.decidir(List.of(achado(Severidade.CRITICA)));

            assertThat(veredito.decisao()).isEqualTo(Decisao.REVISAR);
            assertThat(veredito.severidade()).isEqualTo(Severidade.CRITICA);
            assertThat(veredito.ameacaDetectada()).isTrue();
        }
    }

    @Nested
    class CI {

        @Test
        void abaixoDoLimiarAprova() {
            Veredito veredito = new VereditoCI(Severidade.ALTA, politicaPadrao)
                    .decidir(List.of(achado(Severidade.MEDIA)));

            assertThat(veredito.decisao()).isEqualTo(Decisao.APROVADO);
        }

        @Test
        void noLimiarBloqueia() {
            Veredito veredito = new VereditoCI(Severidade.ALTA, politicaPadrao)
                    .decidir(List.of(achado(Severidade.ALTA)));

            assertThat(veredito.bloqueado()).isTrue();
            assertThat(veredito.justificativa()).contains("ALTA");
        }

        @Test
        void acumuloDeAchadosGravesEscalaAteOLimiar() {
            // Três achados ALTA sobem a severidade geral para CRITICA.
            Veredito veredito = new VereditoCI(Severidade.CRITICA, politicaPadrao).decidir(List.of(
                    achado(Severidade.ALTA), achado(Severidade.ALTA), achado(Severidade.ALTA)));

            assertThat(veredito.bloqueado()).isTrue();
            assertThat(veredito.severidade()).isEqualTo(Severidade.CRITICA);
        }

        @Test
        void semAchadosNuncaBloqueiaMesmoComLimiarMinimo() {
            assertThat(new VereditoCI(Severidade.BAIXA, politicaPadrao).decidir(List.of()).decisao())
                    .isEqualTo(Decisao.APROVADO);
        }

        @Test
        void nuncaPedeRevisao() {
            for (Severidade severidade : Severidade.values()) {
                assertThat(new VereditoCI(Severidade.ALTA, politicaPadrao).decidir(List.of(achado(severidade)))
                        .decisao())
                        .isNotEqualTo(Decisao.REVISAR);
            }
        }

        @Test
        void limiarObrigatorio() {
            assertThatThrownBy(() -> new VereditoCI(null, politicaPadrao))
                    .isInstanceOf(NullPointerException.class);
        }
    }
}