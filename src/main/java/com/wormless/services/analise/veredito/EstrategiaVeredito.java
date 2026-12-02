package com.wormless.services.analise.veredito;

import com.wormless.services.analise.Achado;

import java.util.List;

public interface EstrategiaVeredito {

    Veredito decidir(List<Achado> achados);
}
