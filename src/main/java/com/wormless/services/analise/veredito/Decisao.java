package com.wormless.services.analise.veredito;

public enum Decisao {

    /** Nada que justifique ação: o arquivo segue o fluxo normal. */
    APROVADO,

    /** Há indícios de ameaça e um analista deve avaliar o arquivo. */
    REVISAR,

    /** O arquivo é barrado sem depender de intervenção humana. */
    BLOQUEADO
}
