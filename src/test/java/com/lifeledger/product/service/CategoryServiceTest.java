package com.lifeledger.product.service;

import com.lifeledger.product.domain.ProductCategory;
import com.lifeledger.product.dto.CategoryResponse;
import com.lifeledger.product.repository.ProductCategoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * The public category list: every category, in the repository's name order, as id, code and name.
 */
@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock private ProductCategoryRepository categories;
    @InjectMocks private CategoryService service;

    private static ProductCategory category(long id, String code, String name) {
        ProductCategory category = mock(ProductCategory.class);
        when(category.getId()).thenReturn(id);
        when(category.getCode()).thenReturn(code);
        when(category.getName()).thenReturn(name);
        return category;
    }

    @Test
    void list_mapsEveryCategory_inNameOrder() {
        List<ProductCategory> sorted = List.of(category(2, "APPLIANCE", "Home appliance"),
                category(1, "LAPTOP", "Laptop"), category(3, "PHONE", "Smartphone"));
        when(categories.findAllByOrderByNameAsc()).thenReturn(sorted);

        assertThat(service.list()).containsExactly(
                new CategoryResponse(2L, "APPLIANCE", "Home appliance"),
                new CategoryResponse(1L, "LAPTOP", "Laptop"),
                new CategoryResponse(3L, "PHONE", "Smartphone"));
    }

    @Test
    void list_withNoCategories_isEmpty() {
        when(categories.findAllByOrderByNameAsc()).thenReturn(List.of());

        assertThat(service.list()).isEmpty();
    }
}
