package com.example.hotdeal.setting.application;

import com.example.hotdeal.setting.domain.SettingKey;

public class InvalidSettingValueException extends RuntimeException {

    public InvalidSettingValueException(SettingKey key, String value) {
        super("설정 값이 올바르지 않습니다: " + key.key() + "=" + value);
    }
}
