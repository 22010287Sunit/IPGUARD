package com.ipguard.product.api;

import com.ipguard.domain.product.Portfolio;
import com.ipguard.domain.product.Product;
import static com.ipguard.product.api.ProductApiModels.*;

public final class ProductApiMapper {
    private ProductApiMapper() { }

    public static ProductResponse response(Product product) {
        return new ProductResponse(product.getProductId(), product.getProductCode(), product.getName(),
                product.getIngredient(), product.getStrength(), product.getDosageForm(), product.getRoute(),
                product.getDevelopmentCode(), product.getStatus(), product.getCreatedAt(), product.getUpdatedAt());
    }

    public static ProductSummary summary(Product product) {
        return new ProductSummary(product.getProductId(), product.getProductCode(), product.getName(), product.getStatus());
    }

    public static PortfolioResponse response(Portfolio portfolio, java.util.List<ProductSummary> products,
                                             java.util.List<PatentSummary> patents) {
        return new PortfolioResponse(portfolio.getPortfolioId(), portfolio.getName(), portfolio.getDescription(),
                portfolio.getStatus(), products, portfolio.getCreatedAt(), portfolio.getUpdatedAt(), patents);
    }
}
