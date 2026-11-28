package com.example.hotdeal.setting.application;

import com.example.hotdeal.setting.domain.SettingKey;

/** 설정 값 형식이 잘못됨 (예: 숫자 자리에 문자). */
public class InvalidSettingValueException extends RuntimeException {

    public InvalidSettingValueException(SettingKey key, String value) {
        super("설정 값이 올바르지 않습니다: " + key.key() + "=" + value);
    }
}
