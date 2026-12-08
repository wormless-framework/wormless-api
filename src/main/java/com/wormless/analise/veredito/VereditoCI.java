package com.wormless.analise.veredito;

import com.wormless.analise.Achado;
import com.wormless.analise.politica.PoliticaSeveridade;
import com.wormless.entities.enums.Severidade;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
public class VereditoCI implements EstrategiaVeredito {

    private final Severidade limiar;
    private final PoliticaSeveridade politicaSeveridade;

    public VereditoCI(
            @Value("${wormless.veredito.ci.limiar:ALTA}") Severidade limiar,
            PoliticaSeveridade politicaSeveridade) {
        this.limiar = Objects.requireNonNull(limiar, "limiar");
        this.politicaSeveridade = Objects.requireNonNull(politicaSeveridade, "politicaSeveridade");
    }

    @Override
    public Veredito decidir(List<Achado> achados) {

        Severidade severidade = politicaSeveridade.calcular(achados);

        if (!achados.isEmpty() && severidade.ordinal() >= limiar.ordinal()) {
            return new Veredito(
                    Decisao.BLOQUEADO,
                    severidade,
                    "Severidade " + severidade + " atinge o limiar de bloqueio (" + limiar + ")."
            );
        }

        return new Veredito(
                Decisao.APROVADO,
                severidade,
                "Severidade " + severidade + " abaixo do limiar de bloqueio (" + limiar + ")."
        );
    }

    public Severidade limiar() {
        return limiar;
    }
}
