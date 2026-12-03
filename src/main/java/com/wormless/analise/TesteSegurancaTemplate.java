package com.wormless.analise;

import com.wormless.analise.hook.HookTesteSeguranca;
import com.wormless.analise.mitre.TecnicaMitre;
import com.wormless.entities.enums.Severidade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Comparator;
import java.util.List;

/**
 * Esqueleto de um teste de segurança, no padrão Template Method.
 *
 * <p>{@link #executar(ContextoAnalise)} é final e fixa a sequência invariante
 * que todo teste deve seguir:</p>
 *
 * <ol>
 *   <li>descartar contexto ausente;</li>
 *   <li>consultar {@link #aplicavel(ContextoAnalise)} — o gancho que permite a
 *       um teste se declarar irrelevante para o artefato;</li>
 *   <li><b>hooks externos</b>: {@link HookTesteSeguranca#deveExecutar} e
 *       {@link HookTesteSeguranca#antesDoTeste};</li>
 *   <li>delegar a detecção à subclasse, em {@link #detectar(ContextoAnalise)};</li>
 *   <li>normalizar o retorno em uma lista imutável;</li>
 *   <li>converter falhas inesperadas em um achado, via
 *       {@link #aoFalhar(ContextoAnalise, RuntimeException)};</li>
 *   <li><b>hooks externos</b>: {@link HookTesteSeguranca#aposTeste}, que
 *       podem filtrar, enriquecer ou acrescentar achados.</li>
 * </ol>
 *
 * <p><b>Princípio Aberto/Fechado (SOLID):</b> o algoritmo é {@code final} e os
 * testes concretos não precisam ser editados — fechado para modificação. Os
 * passos 3 e 7 são pontos de extensão: qualquer bean do Spring que implemente
 * {@link HookTesteSeguranca} é injetado aqui automaticamente e passa a
 * envolver todos os testes — aberto para extensão. Sem nenhum hook registrado
 * o comportamento é idêntico ao original.</p>
 *
 * <p>O isolamento também vale para os hooks: um hook com defeito é registrado
 * em log e ignorado, sem derrubar o teste nem a análise.</p>
 */
public abstract class TesteSegurancaTemplate implements TesteSeguranca {

    private static final Logger LOG = LoggerFactory.getLogger(TesteSegurancaTemplate.class);

    /** Hooks externos, já ordenados por {@link HookTesteSeguranca#ordem()}. */
    private List<HookTesteSeguranca> hooks = List.of();

    /**
     * Ponto de injeção dos hooks. O Spring chama este método em todo teste
     * concreto (é herdado), entregando os beans {@link HookTesteSeguranca}
     * registrados. Com {@code required = false}, sem hooks ele simplesmente
     * não é chamado e o teste roda "puro".
     *
     * <p>É {@code final}: uma subclasse não consegue desligar os hooks.</p>
     */
    @Autowired(required = false)
    public final void registrarHooks(List<HookTesteSeguranca> hooks) {
        this.hooks = hooks == null
                ? List.of()
                : hooks.stream()
                        .sorted(Comparator.comparingInt(HookTesteSeguranca::ordem))
                        .toList();
    }

    @Override
    public final List<Achado> executar(ContextoAnalise contexto) {

        if (contexto == null || contexto.conteudo() == null || !aplicavel(contexto)) {
            return List.of();
        }

        // Hook externo: algum hook pode vetar a execução deste teste.
        if (!hooksPermitemExecucao(contexto)) {
            return List.of();
        }

        // Hook externo: observação antes da detecção.
        notificarAntesDoTeste(contexto);

        // Algoritmo fixo do template (inalterado).
        List<Achado> achados;

        try {
            List<Achado> detectados = detectar(contexto);
            achados = detectados == null || detectados.isEmpty() ? List.of() : List.copyOf(detectados);

        } catch (RuntimeException e) {
            achados = List.of(aoFalhar(contexto, e));
        }

        // Hook externo: transformação dos achados, em cadeia.
        return aplicarHooksAposTeste(contexto, achados);
    }

    /**
     * Gancho opcional: decide se o teste faz sentido para este artefato.
     * O padrão é executar sempre.
     */
    protected boolean aplicavel(ContextoAnalise contexto) {
        return true;
    }

    /** Passo obrigatório: a detecção específica de cada teste. */
    protected abstract List<Achado> detectar(ContextoAnalise contexto);

    /**
     * Gancho opcional: como relatar uma falha do próprio teste. O padrão é
     * registrar um achado informativo, de modo que a lacuna de cobertura
     * apareça no relatório em vez de passar despercebida.
     */
    protected Achado aoFalhar(ContextoAnalise contexto, RuntimeException erro) {
        return new Achado(
                id(),
                categoria(),
                Severidade.BAIXA,
                null,
                "O teste '" + nome() + "' não pôde ser concluído; o arquivo não foi coberto por esta verificação.",
                erro.getClass().getSimpleName()
        );
    }

    /** Atalho para montar um achado já preenchido com a identidade do teste. */
    protected Achado achado(Severidade severidade, TecnicaMitre tecnica, String descricao, String evidencia) {
        return new Achado(id(), categoria(), severidade, tecnica, descricao, evidencia);
    }

    // ---------------------------------------------------------------------
    // Execução dos hooks externos (privada: as subclasses não interferem).
    // ---------------------------------------------------------------------

    /** Basta um hook devolver {@code false} para o teste ser pulado. */
    private boolean hooksPermitemExecucao(ContextoAnalise contexto) {
        for (HookTesteSeguranca hook : hooks) {
            try {
                if (!hook.deveExecutar(this, contexto)) {
                    return false;
                }
            } catch (RuntimeException e) {
                registrarFalhaHook(hook, "deveExecutar", e);
            }
        }
        return true;
    }

    private void notificarAntesDoTeste(ContextoAnalise contexto) {
        for (HookTesteSeguranca hook : hooks) {
            try {
                hook.antesDoTeste(this, contexto);
            } catch (RuntimeException e) {
                registrarFalhaHook(hook, "antesDoTeste", e);
            }
        }
    }

    /** Cada hook recebe a saída do anterior; {@code null} vira lista vazia. */
    private List<Achado> aplicarHooksAposTeste(ContextoAnalise contexto, List<Achado> achados) {
        List<Achado> atuais = achados;

        for (HookTesteSeguranca hook : hooks) {
            try {
                List<Achado> transformados = hook.aposTeste(this, contexto, atuais);
                atuais = transformados == null ? List.of() : List.copyOf(transformados);
            } catch (RuntimeException e) {
                registrarFalhaHook(hook, "aposTeste", e);
            }
        }

        return atuais;
    }

    private void registrarFalhaHook(HookTesteSeguranca hook, String etapa, RuntimeException e) {
        LOG.warn(
                "Hook '{}' falhou em {} do teste '{}'; seguindo sem ele.",
                hook.getClass().getSimpleName(),
                etapa,
                id(),
                e
        );
    }
}
