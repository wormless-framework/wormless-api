package com.wormless.controller;

import com.wormless.dto.response.HistoricoRelatorioDTO;
import com.wormless.services.AnaliseJobService;
import com.wormless.services.AuthService;
import com.wormless.entities.RelatorioAmeaca;
import com.wormless.services.RelatorioAmeacaService;
import java.security.Principal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/me/relatorios")
public class HistoricoController {

    private final AnaliseJobService analiseJobService;
    private final RelatorioAmeacaService relatorioAmeacaService;
    private final AuthService authService;

    public HistoricoController(AnaliseJobService analiseJobService,
            RelatorioAmeacaService relatorioAmeacaService,
            AuthService authService) {
        this.analiseJobService = analiseJobService;
        this.relatorioAmeacaService = relatorioAmeacaService;
        this.authService = authService;
    }

    @GetMapping("/analise/{analiseId}")
    public ResponseEntity<RelatorioAmeaca> buscarPorAnaliseId(
            Principal principal,
            @PathVariable Long analiseId) {
        Long userId = authService.buscarPorEmail(principal.getName()).getId();
        return ResponseEntity.ok(relatorioAmeacaService.buscarPorAnaliseIdDoUsuario(analiseId, userId));
    }

    @GetMapping
    public ResponseEntity<Page<HistoricoRelatorioDTO>> listar(
            Principal principal,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamanho) {
        if (pagina < 0 || tamanho < 1 || tamanho > 100) {
            throw new IllegalArgumentException("Paginação inválida.");
        }
        Long userId = authService.buscarPorEmail(principal.getName()).getId();
        return ResponseEntity.ok(analiseJobService.listarHistorico(
                userId, PageRequest.of(pagina, tamanho, Sort.by(Sort.Direction.DESC, "dataInicio"))));
    }
}
