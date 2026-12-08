package com.wormless.analise.politica;

import com.wormless.analise.Achado;
import com.wormless.analise.CategoriaTeste;
import com.wormless.entities.enums.Severidade;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PoliticaSeveridadeTest {

    private static Achado achado(CategoriaTeste categoria, Severidade severidade) {
        return new Achado("T", categoria, severidade, null, "descricao", "evidencia");
    }

    @Test
    void escalonamentoSobeUmNivelComTresAchadosGraves() {
        PoliticaSeveridade politica = new PoliticaEscalonamento();

        List<Achado> doisAltos = List.of(
                achado(CategoriaTeste.ESTATICA, Severidade.ALTA),
                achado(CategoriaTeste.ESTATICA, Severidade.ALTA));
        List<Achado> tresAltos = List.of(
                achado(CategoriaTeste.ESTATICA, Severidade.ALTA),
                achado(CategoriaTeste.ESTATICA, Severidade.ALTA),
                achado(CategoriaTeste.ESTATICA, Severidade.ALTA));

        assertThat(politica.calcular(List.of())).isEqualTo(Severidade.BAIXA);
        assertThat(politica.calcular(doisAltos)).isEqualTo(Severidade.ALTA);
        assertThat(politica.calcular(tresAltos)).isEqualTo(Severidade.CRITICA);
    }

    @Test
    void maiorAchadoNaoEscalaPorQuantidade() {
        PoliticaSeveridade politica = new PoliticaMaiorAchado();

        List<Achado> tresAltos = List.of(
                achado(CategoriaTeste.ESTATICA, Severidade.ALTA),
                achado(CategoriaTeste.REDE, Severidade.ALTA),
                achado(CategoriaTeste.ESTRUTURAL, Severidade.ALTA));

        assertThat(politica.calcular(List.of())).isEqualTo(Severidade.BAIXA);
        assertThat(politica.calcular(tresAltos)).isEqualTo(Severidade.ALTA);
    }

    @Test
    void ponderadaCalculaPontuacaoPorCategoriaESeveridade() {
        PoliticaSeveridade politica = new PoliticaPonderada();

        // HEURISTICA (peso 1) * BAIXA (ordinal 0 + 1 = 1) => 1 ponto (BAIXA)
        assertThat(politica.calcular(List.of(achado(CategoriaTeste.HEURISTICA, Severidade.BAIXA))))
                .isEqualTo(Severidade.BAIXA);

        // ESTATICA (peso 2) * MEDIA (2) => 4 pontos (MEDIA)
        assertThat(politica.calcular(List.of(achado(CategoriaTeste.ESTATICA, Severidade.MEDIA))))
                .isEqualTo(Severidade.MEDIA);

        // REDE (peso 3) * ALTA (3) => 9 pontos (ALTA)
        assertThat(politica.calcular(List.of(achado(CategoriaTeste.REDE, Severidade.ALTA))))
                .isEqualTo(Severidade.ALTA);

        // REPUTACAO (peso 4) * ALTA (3) => 12 pontos (CRITICA)
        assertThat(politica.calcular(List.of(achado(CategoriaTeste.REPUTACAO, Severidade.ALTA))))
                .isEqualTo(Severidade.CRITICA);
    }

    @Test
    void toleranciaZeroElevaQualquerReputacaoParaCritica() {
        PoliticaSeveridade politica = new PoliticaToleranciaZero();

        List<Achado> reputacaoBaixa = List.of(achado(CategoriaTeste.REPUTACAO, Severidade.BAIXA));
        List<Achado> estaticaMedia = List.of(achado(CategoriaTeste.ESTATICA, Severidade.MEDIA));

        assertThat(politica.calcular(reputacaoBaixa)).isEqualTo(Severidade.CRITICA);
        assertThat(politica.calcular(estaticaMedia)).isEqualTo(Severidade.MEDIA);
    }
}