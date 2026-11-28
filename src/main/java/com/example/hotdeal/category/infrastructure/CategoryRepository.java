package com.example.hotdeal.category.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.category.domain.Category;

/** 카테고리 조회. */
public interface CategoryRepository extends JpaRepository<Category, Long> {
}
