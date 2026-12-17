package com.wormless.services;

import com.wormless.entities.Arquivo;
import com.wormless.security.Role;
import com.wormless.security.User;
import org.eclipse.jgit.api.Git;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SandboxServiceDeepScanTest {

    @Mock
    private ArquivoService arquivoService;

    @InjectMocks
    private SandboxService sandboxService;

    @TempDir
    Path repositorio;

    @Test
    void deepScanGravaODonoDoArquivo() throws Exception {
        Files.writeString(repositorio.resolve("script.sh"), "echo ok");
        try (Git git = Git.init().setDirectory(repositorio.toFile()).call()) {
            git.add().addFilepattern("script.sh").call();
            git.commit().setMessage("inicial").setSign(false)
                    .setAuthor("teste", "teste@exemplo.com").call();
        }

        User dono = new User("cliente@exemplo.com", "hash", Role.CLIENT);

        // Interrompe logo após salvar o arquivo: o resto da esteira não importa aqui
        when(arquivoService.salvar(any())).thenThrow(new IllegalStateException("interrompido"));

        assertThatThrownBy(() -> sandboxService.iniciarAnaliseDeRepositorio(
                repositorio.toUri().toString(), "script.sh", null, dono))
                .hasMessage("interrompido");

        ArgumentCaptor<Arquivo> salvo = ArgumentCaptor.forClass(Arquivo.class);
        verify(arquivoService).salvar(salvo.capture());
        assertThat(salvo.getValue().getProprietario()).isSameAs(dono);
        assertThat(salvo.getValue().getNomeOriginal()).isEqualTo("script.sh");
    }
}
