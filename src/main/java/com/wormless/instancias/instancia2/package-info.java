/**
 * Instância 2 — <b>analisador de anexos de e-mail</b>.
 *
 * <p>Cenário: um gateway de e-mail repassa ao Wormless cada anexo recebido,
 * antes de entregá-lo na caixa de entrada. O principal vetor aqui é
 * <b>phishing</b>: links maliciosos e executáveis disfarçados. A esteira é
 * personalizada assim:</p>
 *
 * <ul>
 *   <li>{@link com.wormless.instancias.instancia2.HookPrioridadePhishingEmail}
 *       — achados de rede (links encurtados, IP direto, SMB) passam a ser
 *       críticos ({@code aposTeste});</li>
 *   <li>{@link com.wormless.instancias.instancia2.HookAnexoExecutavelEmail} —
 *       acrescenta um achado novo quando o anexo é um executável, que por
 *       política nunca deve chegar ao destinatário ({@code aposTeste});</li>
 *   <li>{@link com.wormless.instancias.instancia2.HookQuarentenaEmail} —
 *       sinaliza em log os anexos que devem ir para quarentena
 *       ({@code aposTeste}, último da cadeia).</li>
 * </ul>
 *
 * <p>Ativação: {@code wormless.instancia=email} (ou variável de ambiente
 * {@code WORMLESS_INSTANCIA=email}).</p>
 */
package com.wormless.instancias.instancia2;
