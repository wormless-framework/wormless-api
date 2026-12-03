package com.wormless.instancias.instancia2;

import com.wormless.analise.Achado;
import com.wormless.analise.CategoriaTeste;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import com.wormless.entities.enums.Severidade;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Instância e-mail — hook que prioriza indicadores de phishing.
 *
 * <p>Em um anexo de e-mail, um link encurtado ou uma URL com IP direto é quase
 * sempre isca de phishing. Por isso, nesta instância, todo achado da categoria
 * {@code REDE} vira {@code CRITICA}.</p>
 *
 * <p>Hook estendido: <b>{@code aposTeste}</b>, para <i>reclassificar</i>.
 * O teste {@code IOC_REDE} do framework continua o mesmo; só o peso do achado
 * muda nesta aplicação.</p>
 */
@Component
@ConditionalOnProperty(name = "wormless.instancia", havingValue = "email")
public class HookPrioridadePhishingEmail implements HookTesteSeguranca {

    @Override
    public int ordem() {
        return 50;
    }

    @Override
    public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
        return achados.stream()
                .map(HookPrioridadePhishingEmail::priorizar)
                .toList();
    }

    private static Achado priorizar(Achado achado) {

        // Só mexe em achados de rede que ainda não são críticos.
        if (achado.categoria() != CategoriaTeste.REDE || achado.severidade() == Severidade.CRITICA) {
            return achado;
        }

        return new Achado(
                achado.idTeste(),
                achado.categoria(),
                Severidade.CRITICA,
                achado.tecnica(),
                achado.descricao() + " [E-mail: indicador típico de phishing.]",
                achado.evidencia()
        );
    }
}
