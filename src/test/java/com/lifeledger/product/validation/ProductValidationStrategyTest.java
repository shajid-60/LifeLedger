package com.lifeledger.product.validation;

import com.lifeledger.common.exception.BusinessRuleException;
import com.lifeledger.product.domain.ProductCategory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Strategy pattern: each category has its own rules, and the validator picks the strategy by
 * the bean name stored on the category.
 */
class ProductValidationStrategyTest {

    private final LaptopValidationStrategy laptop = new LaptopValidationStrategy();
    private final DesktopValidationStrategy desktop = new DesktopValidationStrategy();

    @ParameterizedTest
    @ValueSource(strings = {"CN0XPS13", "CN-0XPS13-2024-7781", "5CD1234XYZ"})
    void laptop_acceptsValidSerials(String serial) {
        assertThat(laptop.validate(draft(serial, "Dell", LocalDate.of(2024, 3, 10)))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"AB12", "ABCDEFGH", "-ABC12345", "ABC12345-", "ABC 12345", "A1234567890123456789XY"})
    void laptop_rejectsInvalidSerials(String serial) {
        assertThat(laptop.validate(draft(serial, "Dell", null))).isNotEmpty();
    }

    @Test
    void laptop_rejectsPurchaseBefore2000() {
        assertThat(laptop.validate(draft("ABC12345", "Dell", LocalDate.of(1999, 12, 31))))
                .singleElement().asString().contains("before 2000-01-01");
    }

    @Test
    void desktop_acceptsShortSerialAndOldPurchase_thatLaptopRejects() {
        ProductDraft product = draft("HP123", "HP", LocalDate.of(1995, 6, 1));

        assertThat(desktop.validate(product)).isEmpty();
        assertThat(laptop.validate(product)).hasSize(2);
    }

    @Test
    void desktop_customBuild_needsCbPrefixButNoDigit() {
        assertThat(desktop.validate(draft("CB-GAMING", "Custom", null))).isEmpty();
        assertThat(desktop.validate(draft("GAMING-RIG", "custom", null)))
                .singleElement().asString().contains("must start with CB-");
    }

    @Test
    void desktop_brandedSerial_needsDigit() {
        assertThat(desktop.validate(draft("TOWERPC", "Lenovo", null)))
                .singleElement().asString().contains("at least one digit");
    }

    @Test
    void validator_usesStrategyNamedByCategory() {
        ProductValidator validator = new ProductValidator(Map.of(
                LaptopValidationStrategy.BEAN_NAME, laptop, DesktopValidationStrategy.BEAN_NAME, desktop));

        validator.validate(category("DESKTOP", DesktopValidationStrategy.BEAN_NAME), draft("HP123", "HP", null));
        assertThatThrownBy(() -> validator.validate(category("LAPTOP", LaptopValidationStrategy.BEAN_NAME),
                draft("HP123", "HP", null)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Laptop serial number must be 7-20 characters long");
    }

    @Test
    void validator_failsLoudlyForUnknownStrategyBean() {
        ProductValidator validator = new ProductValidator(Map.of(LaptopValidationStrategy.BEAN_NAME, laptop));

        assertThatThrownBy(() -> validator.validate(category("PHONE", "phoneValidationStrategy"),
                draft("ABC12345", "Apple", null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("phoneValidationStrategy");
    }

    private static ProductDraft draft(String serial, String brand, LocalDate purchaseDate) {
        return new ProductDraft(serial, brand, "Model X", purchaseDate);
    }

    private static ProductCategory category(String code, String strategyBean) {
        ProductCategory category = org.springframework.beans.BeanUtils.instantiateClass(ProductCategory.class);
        ReflectionTestUtils.setField(category, "code", code);
        ReflectionTestUtils.setField(category, "name", code);
        ReflectionTestUtils.setField(category, "validationStrategy", strategyBean);
        return category;
    }
}
