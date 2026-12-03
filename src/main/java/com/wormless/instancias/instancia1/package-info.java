/**
 * Instância 1 — <b>versão web</b> do Wormless.
 *
 * <p>Cenário: uma pessoa comum entra no site, faz upload de um arquivo e quer
 * saber se pode abri-lo. O público não é técnico, então esta instância
 * personaliza a esteira assim:</p>
 *
 * <ul>
 *   <li>{@link com.wormless.instancias.instancia1.HookAuditoriaUploadWeb} —
 *       registra em log cada teste executado sobre o upload
 *       ({@code antesDoTeste});</li>
 *   <li>{@link com.wormless.instancias.instancia1.HookOcultarRuidoWeb} —
 *       esconde achados de severidade baixa, que só confundiriam o usuário
 *       leigo ({@code aposTeste});</li>
 *   <li>{@link com.wormless.instancias.instancia1.HookOrientacaoUsuarioWeb} —
 *       acrescenta uma orientação prática ("não abra o arquivo") aos achados
 *       graves ({@code aposTeste}).</li>
 * </ul>
 *
 * <p>Ativação: {@code wormless.instancia=web} (ou variável de ambiente
 * {@code WORMLESS_INSTANCIA=web}).</p>
 */
package com.wormless.instancias.instancia1;
