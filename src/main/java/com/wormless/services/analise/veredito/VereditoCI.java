package com.wormless.services.analise.veredito;

import com.wormless.services.analise.Achado;
import com.wormless.services.analise.ResultadoAnalise;
import com.wormless.entities.enums.Severidade;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;


@Component
public class VereditoCI implements EstrategiaVeredito {

    private final Severidade limiar;

    public VereditoCI(@Value("${wormless.veredito.ci.limiar:ALTA}") Severidade limiar) {
        this.limiar = Objects.requireNonNull(limiar, "limiar");
    }

    @Override
    public Veredito decidir(List<Achado> achados) {

        Severidade severidade = new ResultadoAnalise(achados).severidadeGeral();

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
