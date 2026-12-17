package com.wormless.analise;

/**
 * De onde veio o artefato sob análise.
 *
 * <p>Permite que um hook atue só em uma origem, sem depender de configuração
 * global: os hooks da instância pipeline, por exemplo, só agem sobre jobs
 * vindos de {@link #PIPELINE}.</p>
 */
public enum OrigemAnalise {

    /** Upload manual feito pelo usuário. */
    UPLOAD,

    /** Deep-scan de repositório, vinculado a um {@code PipelineCICD}. */
    PIPELINE
}
