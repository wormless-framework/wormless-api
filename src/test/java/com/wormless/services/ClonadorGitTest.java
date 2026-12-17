package com.wormless.services;

import com.wormless.exception.BusinessException;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.api.errors.GitAPIException;
import org.eclipse.jgit.lib.RefUpdate;
import org.eclipse.jgit.revwalk.RevCommit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Repositório local com três commits: {@code main} só com o README, a branch
 * {@code feature/exe} com o {@code app.exe} e {@code refs/pull/1/head}
 * apontando para outro commit, como o GitHub faz com pull requests.
 */
class ClonadorGitTest {

    @TempDir
    Path origem;

    @TempDir
    Path destino;

    private String url;
    private RevCommit commitMain;
    private RevCommit commitFeature;
    private RevCommit commitPr;

    @BeforeEach
    void criarRepositorio() throws Exception {
        try (Git git = Git.init().setDirectory(origem.toFile()).setInitialBranch("main").call()) {
            commitMain = commitar(git, "README.md", "projeto");

            git.checkout().setCreateBranch(true).setName("feature/exe").call();
            commitFeature = commitar(git, "app.exe", "MZ");

            git.checkout().setCreateBranch(true).setName("pr").call();
            commitPr = commitar(git, "pr.sh", "echo pr");
            RefUpdate pull = git.getRepository().updateRef("refs/pull/1/head");
            pull.setNewObjectId(commitPr);
            pull.update();

            git.checkout().setName("main").call();
            git.branchDelete().setBranchNames("pr").setForce(true).call();
        }
        url = origem.toUri().toString();
    }

    @Test
    void semReferenciaClonaABranchPadrao() throws Exception {
        String commit = ClonadorGit.clonar(url, null, destino.toFile());

        assertThat(commit).isEqualTo(commitMain.name());
        assertThat(destino.resolve("app.exe")).doesNotExist();
    }

    @Test
    void nomeDeBranchClonaAquelaBranch() throws Exception {
        String commit = ClonadorGit.clonar(url, "feature/exe", destino.toFile());

        assertThat(commit).isEqualTo(commitFeature.name());
        assertThat(destino.resolve("app.exe")).exists();
    }

    @Test
    void refDePullRequestClonaOCommitDoPr() throws Exception {
        String commit = ClonadorGit.clonar(url, "refs/pull/1/head", destino.toFile());

        assertThat(commit).isEqualTo(commitPr.name());
        assertThat(destino.resolve("pr.sh")).exists();
    }

    @Test
    void referenciaInvalidaERecusada() {
        assertThatThrownBy(() -> ClonadorGit.clonar(url, "main..x", destino.toFile()))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void referenciaInexistenteFalhaNoFetch() {
        assertThatThrownBy(() -> ClonadorGit.clonar(url, "nao-existe", destino.toFile()))
                .isInstanceOf(GitAPIException.class);
    }

    private RevCommit commitar(Git git, String arquivo, String conteudo) throws Exception {
        Files.writeString(origem.resolve(arquivo), conteudo);
        git.add().addFilepattern(arquivo).call();
        return git.commit().setMessage(arquivo).setSign(false)
                .setAuthor("teste", "teste@exemplo.com").call();
    }
}
