package com.ipguard.product.api;

import com.ipguard.product.api.ProductApiModels.PageResponse;
import com.ipguard.product.api.ProductApiModels.PortfolioRequest;
import com.ipguard.product.api.ProductApiModels.PortfolioResponse;
import com.ipguard.product.service.PortfolioService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
@RequestMapping("/api/portfolios")
public class PortfolioController {
    private final PortfolioService portfolios;
    public PortfolioController(PortfolioService portfolios) { this.portfolios = portfolios; }

    @PostMapping
    public ResponseEntity<PortfolioResponse> create(@Valid @RequestBody PortfolioRequest request, Authentication auth) {
        PortfolioResponse response = portfolios.create(request, auth);
        return ResponseEntity.created(URI.create("/api/portfolios/" + response.id())).body(response);
    }

    @GetMapping
    public PageResponse<PortfolioResponse> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                                                 @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
                                                 @RequestParam(required = false) String search,
                                                 @RequestParam(defaultValue = "false") boolean includeArchived,
                                                 Authentication auth) {
        return portfolios.list(page, size, search, includeArchived, auth);
    }

    @GetMapping("/{id}")
    public PortfolioResponse get(@PathVariable @Min(1) long id, Authentication auth) {
        return portfolios.get(id, auth);
    }

    @PostMapping("/{id}/archive")
    public PortfolioResponse archive(@PathVariable @Min(1) long id, Authentication auth) {
        return portfolios.archive(id, auth);
    }

    @PutMapping("/{id}/products/{productId}")
    public PortfolioResponse assignProduct(@PathVariable @Min(1) long id, @PathVariable @Min(1) long productId,
                                           Authentication auth) {
        return portfolios.assignProduct(id, productId, auth);
    }

    @DeleteMapping("/{id}/products/{productId}")
    public ResponseEntity<Void> removeProduct(@PathVariable @Min(1) long id, @PathVariable @Min(1) long productId,
                                              Authentication auth) {
        portfolios.removeProduct(id, productId, auth);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/patents/{patentId}")
    public PortfolioResponse assignPatent(@PathVariable @Min(1) long id, @PathVariable @Min(1) long patentId,
                                          Authentication auth) {
        return portfolios.assignPatent(id, patentId, auth);
    }

    @DeleteMapping("/{id}/patents/{patentId}")
    public ResponseEntity<Void> removePatent(@PathVariable @Min(1) long id, @PathVariable @Min(1) long patentId,
                                             Authentication auth) {
        portfolios.removePatent(id, patentId, auth);
        return ResponseEntity.noContent().build();
    }
}
