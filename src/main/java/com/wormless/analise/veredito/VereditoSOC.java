package com.wormless.analise.veredito;

import com.wormless.analise.Achado;
import com.wormless.analise.politica.PoliticaSeveridade;
import com.wormless.entities.enums.Severidade;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

@Component
public class VereditoSOC implements EstrategiaVeredito {

    private final PoliticaSeveridade politicaSeveridade;

    public VereditoSOC(PoliticaSeveridade politicaSeveridade) {
        this.politicaSeveridade = Objects.requireNonNull(politicaSeveridade, "politicaSeveridade");
    }

    @Override
    public Veredito decidir(List<Achado> achados) {

        Severidade severidade = politicaSeveridade.calcular(achados);

        if (severidade.ordinal() >= Severidade.MEDIA.ordinal()) {
            return new Veredito(
                    Decisao.REVISAR,
                    severidade,
                    "Severidade " + severidade + ": encaminhado para revisão do analista."
            );
        }

        return new Veredito(
                Decisao.APROVADO,
                severidade,
                achados.isEmpty()
                        ? "Nenhum achado."
                        : "Apenas observações de baixa severidade."
        );
    }
}
