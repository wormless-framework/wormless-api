package com.wormless.services;

import com.wormless.analise.ResultadoAnalise;
import com.wormless.entities.AnaliseJob;
import com.wormless.entities.RelatorioAmeaca;

/**
 * Facade da geração de relatório: o ponto único pelo qual os serviços pedem o
 * relatório de uma análise, sem conhecer os geradores do hook 3
 * ({@code com.wormless.analise.relatorio}).
 */
public interface AnaliseIAService {

    /** Gera o relatório da análise com o gerador adequado à origem do job. */
    RelatorioAmeaca analisar(ResultadoAnalise resultado, AnaliseJob analiseJob);
}
