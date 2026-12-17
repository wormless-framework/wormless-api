/**
 * Instâncias do framework Wormless.
 *
 * <p>Cada subpacote é uma <b>aplicação</b> construída sobre o mesmo framework
 * ({@code com.wormless.analise}). Nenhuma instância edita o código do
 * framework (princípio Aberto/Fechado): todas apenas <b>estendem os hooks</b>
 * do {@link com.wormless.analise.TesteSegurancaTemplate}, registrando beans que
 * implementam {@link com.wormless.analise.hook.HookTesteSeguranca}.</p>
 *
 * <ul>
 *   <li>{@code instancia1} — <b>uso web</b>: upload manual feito por um usuário
 *       comum no site. Ativação: {@code wormless.instancia=web}.</li>
 *   <li>{@code instancia2} — <b>verificador de e-mails</b>: anexos recebidos
 *       por e-mail. Ativação: {@code wormless.instancia=email}.</li>
 *   <li>{@code instancia3} — <b>verificador de pipelines</b>: artefatos gerados
 *       pelo build CI/CD. Ativação: automática, por job — os hooks agem só
 *       quando o job vem de um pipeline ({@code ContextoAnalise#vemDePipeline}).</li>
 * </ul>
 *
 * <p>Os hooks das instâncias atuam no <b>hook 1</b> (dentro de cada teste de
 * segurança): decidem se o teste roda e ajustam os achados dele. A decisão
 * final continua com o <b>hook 2</b> ({@code com.wormless.analise.veredito}) e
 * a severidade com a {@code com.wormless.analise.politica.PoliticaSeveridade},
 * que recebem esses achados já ajustados.</p>
 *
 * <p>Seguindo o padrão das políticas de severidade, os hooks web e e-mail são
 * anotados com {@code @ConditionalOnProperty}, então só entra na esteira a
 * instância escolhida. Sem a propriedade, o framework roda "puro" para
 * uploads manuais:</p>
 *
 * <pre>
 * WORMLESS_INSTANCIA=web      ./mvnw spring-boot:run
 * WORMLESS_INSTANCIA=email    ./mvnw spring-boot:run
 * </pre>
 *
 * <p>Os hooks de pipeline ficam sempre registrados, mas cada um verifica a
 * origem do job: jobs de deep-scan vinculados a um {@code PipelineCICD}
 * recebem a personalização da instância 3, e os demais passam intactos.</p>
 */
package com.wormless.instancias;
