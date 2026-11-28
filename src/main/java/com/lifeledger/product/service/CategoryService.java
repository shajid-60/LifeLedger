package com.lifeledger.product.service;

import com.lifeledger.product.dto.CategoryResponse;
import com.lifeledger.product.repository.ProductCategoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class CategoryService {

    private final ProductCategoryRepository categories;

    public CategoryService(ProductCategoryRepository categories) {
        this.categories = categories;
    }

    public List<CategoryResponse> list() {
        return categories.findAllByOrderByNameAsc().stream().map(CategoryResponse::of).toList();
    }
}
