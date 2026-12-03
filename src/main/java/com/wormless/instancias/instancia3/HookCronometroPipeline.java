package com.wormless.instancias.instancia3;

import com.wormless.analise.Achado;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Instância pipeline — hook que cronometra cada teste.
 *
 * <p>Jobs de CI têm tempo limite. Este hook mede quanto cada teste demorou e
 * avisa quando um deles passa do orçamento, para o time saber qual teste está
 * deixando o build lento.</p>
 *
 * <p>Hooks estendidos: <b>{@code antesDoTeste}</b> (dispara o cronômetro) e
 * <b>{@code aposTeste}</b> (para o cronômetro). Os achados passam adiante sem
 * alteração: este hook só observa.</p>
 */
@Component
@ConditionalOnProperty(name = "wormless.instancia", havingValue = "pipeline")
public class HookCronometroPipeline implements HookTesteSeguranca {

    private static final Logger LOG = LoggerFactory.getLogger(HookCronometroPipeline.class);

    /** Orçamento de tempo por teste, em milissegundos. */
    private static final long ORCAMENTO_MS = 2_000;

    /**
     * Instante de início do teste em execução. É {@link ThreadLocal} porque o
     * bean é único (singleton) e várias análises podem rodar em paralelo, cada
     * uma na sua thread.
     */
    private final ThreadLocal<Long> inicio = new ThreadLocal<>();

    @Override
    public int ordem() {
        return 20;
    }

    @Override
    public void antesDoTeste(TesteSeguranca teste, ContextoAnalise contexto) {
        inicio.set(System.nanoTime());
    }

    @Override
    public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {

        Long comeco = inicio.get();
        inicio.remove(); // evita vazamento de memória em threads reaproveitadas pelo servidor

        if (comeco != null) {
            long duracaoMs = (System.nanoTime() - comeco) / 1_000_000;

            if (duracaoMs > ORCAMENTO_MS) {
                LOG.warn("[PIPELINE] Teste '{}' levou {} ms (orçamento: {} ms).", teste.id(), duracaoMs, ORCAMENTO_MS);
            } else {
                LOG.debug("[PIPELINE] Teste '{}' levou {} ms.", teste.id(), duracaoMs);
            }
        }

        // Só observa: devolve os achados exatamente como recebeu.
        return achados;
    }
}
