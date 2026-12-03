package com.wormless.analise.hook;

import com.wormless.analise.Achado;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.TesteSeguranca;
import com.wormless.analise.TesteSegurancaTemplate;

import java.util.List;

/**
 * Ponto de extensão (hook) da esteira de testes de segurança.
 *
 * <p>Aplica o princípio Aberto/Fechado (o "O" do SOLID): o algoritmo
 * {@link TesteSegurancaTemplate#executar(ContextoAnalise)} é {@code final} e os
 * testes concretos ficam <b>fechados para modificação</b>, enquanto o
 * comportamento em volta de cada teste fica <b>aberto para extensão</b>. Quem
 * usa o Wormless como framework estende os testes apenas registrando um bean
 * do Spring que implemente esta interface, sem alterar nenhuma classe
 * existente — no mesmo estilo de {@code EstrategiaVeredito} (hook 2) e
 * {@code PoliticaSeveridade}.</p>
 *
 * <p>Para cada teste, o próprio template chama os hooks nesta sequência:</p>
 *
 * <ol>
 *   <li>{@link #deveExecutar(TesteSeguranca, ContextoAnalise)} — se algum hook
 *       devolver {@code false}, o teste é pulado;</li>
 *   <li>{@link #antesDoTeste(TesteSeguranca, ContextoAnalise)};</li>
 *   <li>o passo {@code detectar()} do teste é executado;</li>
 *   <li>{@link #aposTeste(TesteSeguranca, ContextoAnalise, List)} — cada hook
 *       recebe os achados devolvidos pelo hook anterior e pode filtrar,
 *       enriquecer ou acrescentar achados.</li>
 * </ol>
 *
 * <p>Todos os métodos têm implementação padrão neutra, então um hook
 * sobrescreve somente o que precisa. Um hook com defeito é isolado pelo template:
 * a falha é registrada em log e a análise continua.</p>
 *
 * <p>Exemplo de extensão:</p>
 *
 * <pre>{@code
 * @Component
 * public class IgnorarEntropiaEmImagens implements HookTesteSeguranca {
 *
 *     @Override
 *     public boolean deveExecutar(TesteSeguranca teste, ContextoAnalise contexto) {
 *         return !("ENTROPIA".equals(teste.id())
 *                 && contexto.tipoMime() != null
 *                 && contexto.tipoMime().startsWith("image/"));
 *     }
 * }
 * }</pre>
 */
public interface HookTesteSeguranca {

    /** Posição do hook na cadeia; valores menores executam antes. */
    default int ordem() {
        return 100;
    }

    /** Hook de guarda: decide se o teste roda sobre este contexto. */
    default boolean deveExecutar(TesteSeguranca teste, ContextoAnalise contexto) {
        return true;
    }

    /** Hook executado imediatamente antes do teste. */
    default void antesDoTeste(TesteSeguranca teste, ContextoAnalise contexto) {
    }

    /**
     * Hook executado após o teste, podendo transformar os achados.
     *
     * @param achados achados do teste (ou do hook anterior), nunca nulo
     * @return achados a repassar adiante; {@code null} equivale a nenhum achado
     */
    default List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
        return achados;
    }
}
