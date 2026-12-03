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
 *       pelo build CI/CD. Ativação: {@code wormless.instancia=pipeline}.</li>
 * </ul>
 *
 * <p>Os hooks das instâncias atuam no <b>hook 1</b> (dentro de cada teste de
 * segurança): decidem se o teste roda e ajustam os achados dele. A decisão
 * final continua com o <b>hook 2</b> ({@code com.wormless.analise.veredito}) e
 * a severidade com a {@code com.wormless.analise.politica.PoliticaSeveridade},
 * que recebem esses achados já ajustados.</p>
 *
 * <p>Seguindo o padrão das políticas de severidade, cada hook é anotado com
 * {@code @ConditionalOnProperty}, então só entra na esteira a instância
 * escolhida. Sem a propriedade, o framework roda "puro", exatamente como
 * antes:</p>
 *
 * <pre>
 * WORMLESS_INSTANCIA=web      ./mvnw spring-boot:run
 * WORMLESS_INSTANCIA=email    ./mvnw spring-boot:run
 * WORMLESS_INSTANCIA=pipeline ./mvnw spring-boot:run
 * </pre>
 */
package com.wormless.instancias;
