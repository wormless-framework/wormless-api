package com.wormless.analise.politica;

import com.wormless.analise.Achado;
import com.wormless.entities.enums.Severidade;
import com.wormless.analise.CategoriaTeste;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.List;

@Component
@ConditionalOnProperty(
    name = "wormless.analise.politica-severidade",
    havingValue = "ponderada"
)
public class PoliticaPonderada implements PoliticaSeveridade {

    // atribui um peso para cada categoria
    private static final Map<CategoriaTeste, Integer> PESO_CATEGORIA = Map.of(
        CategoriaTeste.REPUTACAO, 4,
        CategoriaTeste.ESTRUTURAL, 3,
        CategoriaTeste.REDE, 3,
        CategoriaTeste.ESTATICA, 2,
        CategoriaTeste.HEURISTICA, 1
    );

    @Override
    public Severidade calcular(List<Achado> achados) {
        // se a lista de achados estiver vazia ou nula, severidade é baixa
        if (achados == null || achados.isEmpty()) {
            return Severidade.BAIXA;
        }

        //soma o peso de cada achado na lista
        int pontuacao = achados.stream()
            .mapToInt(achado -> PESO_CATEGORIA.getOrDefault(achado.categoria(), 1)
                    * (achado.severidade().ordinal() + 1))
            .sum();


        if (pontuacao >= 12) {
            return Severidade.CRITICA;
        }
        if (pontuacao >= 7) {
            return Severidade.ALTA;
        }
        if (pontuacao >= 3) {
            return Severidade.MEDIA;
        }
        return Severidade.BAIXA;
    }
}