package com.wormless.services.analise.veredito;

import com.wormless.services.analise.Achado;
import com.wormless.services.analise.ResultadoAnalise;
import com.wormless.entities.enums.Severidade;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class VereditoSOC implements EstrategiaVeredito {

    @Override
    public Veredito decidir(List<Achado> achados) {

        Severidade severidade = new ResultadoAnalise(achados).severidadeGeral();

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
