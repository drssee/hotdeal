package com.example.hotdeal.setting.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.setting.domain.Setting;

/** 설정 값 조회·저장. */
public interface SettingRepository extends JpaRepository<Setting, String> {
}
