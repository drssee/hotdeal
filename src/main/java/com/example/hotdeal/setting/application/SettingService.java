package com.example.hotdeal.setting.application;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.hotdeal.setting.domain.Setting;
import com.example.hotdeal.setting.domain.SettingKey;
import com.example.hotdeal.setting.infrastructure.SettingRepository;

/** 운영 값 조회·변경 (#11). DB 값이 우선이고, 없으면 코드 기본값을 쓴다. */
@Service
public class SettingService {

    private final SettingRepository settingRepository;
    private final Clock clock;

    public SettingService(SettingRepository settingRepository, Clock clock) {
        this.settingRepository = settingRepository;
        this.clock = clock;
    }

    /** DB 값이 있으면 그 값, 없으면 코드 기본값. */
    @Transactional(readOnly = true)
    public String get(SettingKey key) {
        return settingRepository.findById(key.key())
                .map(Setting::getValue)
                .orElse(key.defaultValue());
    }

    /** 정수 설정 값. */
    public int getInt(SettingKey key) {
        return parseInt(key, get(key));
    }

    /** 현재 모든 설정이 정수형이므로 저장 시점에 검증해 잘못된 값이 DB에 들어가지 않게 한다. */
    @Transactional
    public void set(SettingKey key, String value) {
        parseInt(key, value);
        Instant now = clock.instant();
        settingRepository.findById(key.key())
                .ifPresentOrElse(
                        setting -> setting.changeValue(value, now),
                        () -> settingRepository.save(new Setting(key, value, now)));
    }

    private static int parseInt(SettingKey key, String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new InvalidSettingValueException(key, value);
        }
    }
}
