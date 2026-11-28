package com.example.hotdeal.category.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.category.domain.Category;

public interface CategoryRepository extends JpaRepository<Category, Long> {
}
