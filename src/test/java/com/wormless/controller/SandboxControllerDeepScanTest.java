package com.wormless.controller;

import com.wormless.dto.request.RepositorioRequestDTO;
import com.wormless.security.Role;
import com.wormless.security.User;
import com.wormless.security.UserRepository;
import com.wormless.services.SandboxService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.security.Principal;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SandboxControllerDeepScanTest {

    private static final String REPO = "https://github.com/exemplo/repo.git";

    @Mock
    private SandboxService sandboxService;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private SandboxController controller;

    private final RepositorioRequestDTO pedido =
            new RepositorioRequestDTO(REPO, "scripts/deploy.sh", "refs/pull/1/head");

    @Test
    void semLoginAnalisaSemDono() {
        controller.deepScanRepositorio(pedido, null);

        verify(sandboxService).iniciarAnaliseDeRepositorio(
                REPO, "scripts/deploy.sh", "refs/pull/1/head", null);
        verifyNoInteractions(userRepository);
    }

    @Test
    void comLoginGravaOUsuarioComoDono() {
        User cliente = new User("cliente@exemplo.com", "hash", Role.CLIENT);
        Principal principal = () -> "cliente@exemplo.com";
        when(userRepository.findByEmail("cliente@exemplo.com")).thenReturn(Optional.of(cliente));

        controller.deepScanRepositorio(pedido, principal);

        verify(sandboxService).iniciarAnaliseDeRepositorio(
                REPO, "scripts/deploy.sh", "refs/pull/1/head", cliente);
    }
}
