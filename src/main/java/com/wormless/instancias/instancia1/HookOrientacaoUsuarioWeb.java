package com.wormless.instancias.instancia1;

import com.wormless.analise.Achado;
import com.wormless.analise.ContextoAnalise;
import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.TesteSeguranca;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Instância web — hook que traduz o achado em uma ação para o usuário.
 *
 * <p>O framework descreve <i>o que</i> foi encontrado. O usuário da versão web
 * precisa saber <i>o que fazer</i>. Este hook acrescenta uma orientação ao
 * final da descrição de cada achado grave.</p>
 *
 * <p>Hook estendido: <b>{@code aposTeste}</b>, usado aqui para
 * <i>enriquecer</i> os achados. Como {@link Achado} é imutável, o hook cria um
 * novo achado em vez de modificar o original.</p>
 */
@Component
@ConditionalOnProperty(name = "wormless.instancia", havingValue = "web")
public class HookOrientacaoUsuarioWeb implements HookTesteSeguranca {

    private static final String ORIENTACAO_CRITICA =
            " O que fazer: NÃO abra este arquivo e apague-o. Se ele veio de alguém conhecido, "
                    + "confirme por outro meio se essa pessoa realmente o enviou.";

    private static final String ORIENTACAO_ALTA =
            " O que fazer: evite abrir este arquivo até confirmar a origem dele.";

    /** Roda depois do filtro de ruído (ordem 100). */
    @Override
    public int ordem() {
        return 200;
    }

    @Override
    public List<Achado> aposTeste(TesteSeguranca teste, ContextoAnalise contexto, List<Achado> achados) {
        return achados.stream()
                .map(this::orientar)
                .toList();
    }

    /** Devolve o achado com a orientação anexada, ou o próprio achado se não for grave. */
    private Achado orientar(Achado achado) {

        String orientacao = switch (achado.severidade()) {
            case CRITICA -> ORIENTACAO_CRITICA;
            case ALTA -> ORIENTACAO_ALTA;
            default -> null;
        };

        if (orientacao == null) {
            return achado;
        }

        // Reconstrói o achado mantendo todos os campos e trocando só a descrição.
        return new Achado(
                achado.idTeste(),
                achado.categoria(),
                achado.severidade(),
                achado.tecnica(),
                achado.descricao() + orientacao,
                achado.evidencia()
        );
    }
}
