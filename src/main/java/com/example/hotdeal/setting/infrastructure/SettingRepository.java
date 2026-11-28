package com.example.hotdeal.setting.infrastructure;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.hotdeal.setting.domain.Setting;

public interface SettingRepository extends JpaRepository<Setting, String> {
}
