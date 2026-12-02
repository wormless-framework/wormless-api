package com.wormless.analise.veredito;

import com.wormless.analise.Achado;

import java.util.List;

public interface EstrategiaVeredito {

    Veredito decidir(List<Achado> achados);
}
