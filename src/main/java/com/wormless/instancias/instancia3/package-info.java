/**
 * Instância 3 — <b>analisador de pipeline CI/CD</b>.
 *
 * <p>Cenário: a cada build, a pipeline (ex.: GitHub Actions) envia os
 * artefatos gerados — executáveis, pacotes {@code .zip} — para o Wormless
 * antes do deploy. O público é técnico e automatizado: o que importa é ser
 * rápido, ter poucos falsos positivos e barrar o build quando houver risco
 * real. A esteira é personalizada assim:</p>
 *
 * <ul>
 *   <li>{@link com.wormless.instancias.instancia3.HookEscopoPipeline} — pula
 *       testes que só geram falso positivo em artefato de build
 *       ({@code deveExecutar});</li>
 *   <li>{@link com.wormless.instancias.instancia3.HookCronometroPipeline} —
 *       mede o tempo de cada teste, para não estourar o tempo do job de CI
 *       ({@code antesDoTeste} + {@code aposTeste});</li>
 *   <li>{@link com.wormless.instancias.instancia3.HookToleranciaZeroPipeline}
 *       — endurece a política: achados estruturais e de rede sobem de nível,
 *       o que faz o build ser barrado ({@code aposTeste}).</li>
 * </ul>
 *
 * <p>Ativação: automática, por job. Os hooks estão sempre registrados, mas só
 * agem quando o job veio de um pipeline — isto é, quando o {@code AnaliseJob}
 * está vinculado a um {@code PipelineCICD} e o {@code ContextoAnalise} tem
 * origem {@link com.wormless.analise.OrigemAnalise#PIPELINE}. Uploads manuais
 * passam por eles sem alteração.</p>
 */
package com.wormless.instancias.instancia3;
