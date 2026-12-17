package com.wormless.services;

import com.wormless.exception.BusinessException;
import com.wormless.exception.ResourceNotFoundException;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.ObjectId;
import org.eclipse.jgit.lib.Ref;
import org.eclipse.jgit.lib.Repository;

import java.io.File;
import java.io.IOException;

/**
 * Clone raso (só o último commit) de um repositório para análise.
 *
 * <p>Sem referência, clona a branch padrão. Com referência, busca só ela:
 * pode ser o nome de uma branch ({@code feature/x}) ou uma ref completa,
 * como {@code refs/pull/12/head}, que é como a pipeline de CI aponta para o
 * commit de um pull request.
 */
public final class ClonadorGit {

    private static final String REF_ALVO = "refs/wormless/alvo";

    private ClonadorGit() {
    }

    /**
     * Clona {@code url} em {@code destino}, que deve existir e estar vazio.
     *
     * @return o id do commit clonado
     */
    public static String clonar(String url, String referencia, File destino)
            throws GitAPIException, IOException {

        if (referencia == null || referencia.isBlank()) {
            try (Git git = Git.cloneRepository()
                    .setURI(url)
                    .setDirectory(destino)
                    .setDepth(1)
                    .call()) {
                return commitAtual(git);
            }
        }

        String ref = normalizar(referencia);

        try (Git git = Git.init().setDirectory(destino).call()) {
            git.fetch()
                    .setRemote(url)
                    .setRefSpecs("+" + ref + ":" + REF_ALVO)
                    .setDepth(1)
                    .call();

            Ref alvo = git.getRepository().exactRef(REF_ALVO);
            if (alvo == null || alvo.getObjectId() == null) {
                throw new ResourceNotFoundException(
                        "Referência não encontrada no repositório: " + referencia);
            }

            git.checkout().setName(alvo.getObjectId().name()).call();
            return alvo.getObjectId().name();
        }
    }

    /** Nome de branch vira {@code refs/heads/...}; refs completas passam direto. */
    static String normalizar(String referencia) {
        String ref = referencia.trim();
        if (!ref.startsWith("refs/")) {
            ref = "refs/heads/" + ref;
        }
        if (!Repository.isValidRefName(ref)) {
            throw new BusinessException("Referência Git inválida: " + referencia);
        }
        return ref;
    }

    private static String commitAtual(Git git) throws IOException {
        ObjectId head = git.getRepository().resolve("HEAD");
        return head == null ? null : head.name();
    }
}
