package com.wormless.analise.politica;

import com.wormless.analise.Achado;
import com.wormless.entities.enums.Severidade;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
@ConditionalOnProperty(
    name = "wormless.analise.politica-severidade",
    havingValue = "escalonamento",
    matchIfMissing = true
)
public class PoliticaSeveridadeEscalonamento
        implements PoliticaSeveridade {

    private static final int ACHADOS_GRAVES_PARA_ESCALAR = 3;
    // a ideia é analisar todos os achados, identidicar o mais grave,
    // verificar se a quantidade de achados graves é suficinete para 
    // aumtentar a severidade geral


    @Override
    public Severidade calcular(List<Achado> achados) {
        // se a lista de achados estiver vazia ou nula, severidade é baixa
        if (achados == null || achados.isEmpty()) {
            return Severidade.BAIXA;
        }

        // Encontra a maior severidade
        Severidade maior = achados.stream()
            .map(Achado::severidade)
            .max(Comparator.comparingInt(Severidade::ordinal))
            .orElse(Severidade.BAIXA);

        // Contar quantos achados possuem severidade >= ALTA 
        long quantidadeGraves = achados.stream()
            .filter(a -> a.severidade().ordinal() >= Severidade.ALTA.ordinal())
            .count();

        // Verifica se deve aumentar a severidade
        if (quantidadeGraves >= ACHADOS_GRAVES_PARA_ESCALAR
            && maior.ordinal() < Severidade.CRITICA.ordinal()) {

            return Severidade.values()[maior.ordinal() + 1];
        }

        return maior;
    }
}
