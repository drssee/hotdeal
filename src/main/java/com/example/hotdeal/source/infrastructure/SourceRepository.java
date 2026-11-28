package com.example.hotdeal.source.infrastructure;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.source.domain.Source;

public interface SourceRepository extends JpaRepository<Source, Long> {

    Optional<Source> findByCode(String code);
}
