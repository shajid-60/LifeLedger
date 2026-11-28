package com.lifeledger.product.web;

import com.lifeledger.product.dto.CategoryResponse;
import com.lifeledger.product.service.CategoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Categories", description = "Product categories (LAPTOP, DESKTOP)")
@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @Operation(summary = "List product categories (public)")
    @GetMapping
    public List<CategoryResponse> list() {
        return service.list();
    }
}
