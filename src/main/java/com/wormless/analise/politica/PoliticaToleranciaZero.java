package com.wormless.analise.politica;

import com.wormless.analise.Achado;
import com.wormless.analise.CategoriaTeste;
import com.wormless.entities.enums.Severidade;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
@ConditionalOnProperty(
    name = "wormless.analise.politica-severidade",
    havingValue = "tolerancia-zero"
)
public class PoliticaToleranciaZero implements PoliticaSeveridade {
    @Override
    public Severidade calcular(List<Achado> achados) {
        // se a lista de achados estiver vazia ou nula, severidade é baixa
        if (achados == null || achados.isEmpty()) {
            return Severidade.BAIXA;
        }

        // verifica se algum achado é da categoria REPUTACAO (CatergoriaTeste)
        boolean temReputacao = achados.stream()
            .anyMatch(achado -> achado.categoria() == CategoriaTeste.REPUTACAO);

        // se tiver, retorna severidade critica
        if (temReputacao) {
            return Severidade.CRITICA;
        }

        // retorna a severidade do achado mais critico
        return achados.stream()
            .map(Achado::severidade)
            .max(Comparator.comparingInt(Severidade::ordinal))
            .orElse(Severidade.BAIXA);
    }
}