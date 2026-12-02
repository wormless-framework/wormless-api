package com.wormless.services.analise.veredito;

import com.wormless.entities.enums.Severidade;

import java.util.Objects;

public record Veredito(Decisao decisao, Severidade severidade, String justificativa) {

    public Veredito {
        Objects.requireNonNull(decisao, "decisao");
        Objects.requireNonNull(severidade, "severidade");
    }

    /** Qualquer decisão diferente de {@link Decisao#APROVADO} indica ameaça. */
    public boolean ameacaDetectada() {
        return decisao != Decisao.APROVADO;
    }

    public boolean bloqueado() {
        return decisao == Decisao.BLOQUEADO;
    }
}
