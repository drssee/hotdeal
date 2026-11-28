package com.example.hotdeal.setting.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 운영 설정 값 1개 (settings 테이블의 행). */
@Entity
@Table(name = "settings")
public class Setting {

    @Id
    @Column(name = "setting_key", length = 100)
    private String key;

    @Column(nullable = false, length = 500)
    private String value;

    @Column(nullable = false)
    private Instant updatedAt;

    protected Setting() {
    }

    public Setting(SettingKey key, String value, Instant updatedAt) {
        this.key = key.key();
        this.value = value;
        this.updatedAt = updatedAt;
    }

    public void changeValue(String value, Instant updatedAt) {
        this.value = value;
        this.updatedAt = updatedAt;
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
