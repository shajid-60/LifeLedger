package com.lifeledger;

import com.lifeledger.passport.service.CachingQrCodeGenerator;
import com.lifeledger.passport.service.QrCodeGenerator;
import com.lifeledger.product.service.ProductService;
import com.lifeledger.product.validation.ProductValidationStrategy;
import com.lifeledger.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks how the patterns are wired in the running application, not just in isolation.
 */
class DesignPatternWiringTest extends AbstractIntegrationTest {

    @Autowired
    private ApplicationContext context;

    @Autowired
    private QrCodeGenerator qrCodeGenerator;

    @Test
    void proxy_isWhatCallersGet() {
        assertThat(qrCodeGenerator).isInstanceOf(CachingQrCodeGenerator.class);
    }

    @Test
    void singleton_springServicesAreSharedInstances() {
        assertThat(context.getBean(ProductService.class)).isSameAs(context.getBean(ProductService.class));
        assertThat(context.isSingleton("productService")).isTrue();
    }

    @Test
    void strategy_oneBeanPerCategory_namedInTheDatabase() {
        var strategyBeans = context.getBeansOfType(ProductValidationStrategy.class).keySet();
        var namesInDb = jdbc.queryForList("SELECT validation_strategy FROM product_categories", String.class);

        assertThat(strategyBeans).containsAll(namesInDb);
    }
}
