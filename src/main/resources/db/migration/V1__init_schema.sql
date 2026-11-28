-- 회원
CREATE TABLE users
(
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    plan          VARCHAR(20)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
);

-- 사용자 알림 채널 (#7, #13: 사용자당 1개)
CREATE TABLE user_channels
(
    id                   BIGINT       NOT NULL AUTO_INCREMENT,
    user_id              BIGINT       NOT NULL,
    channel_type         VARCHAR(20)  NOT NULL,
    address              VARCHAR(255) NOT NULL,
    verified             BOOLEAN      NOT NULL,
    status               VARCHAR(20)  NOT NULL,
    consecutive_failures INT          NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_user_channels_user UNIQUE (user_id),
    CONSTRAINT fk_user_channels_user FOREIGN KEY (user_id) REFERENCES users (id)
);

-- 수집 소스 + 폴링 설정 (#9, #11)
CREATE TABLE sources
(
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    code                 VARCHAR(30)   NOT NULL,
    name                 VARCHAR(100)  NOT NULL,
    fetch_type           VARCHAR(20)   NOT NULL,
    url                  VARCHAR(1000) NOT NULL,
    enabled              BOOLEAN       NOT NULL,
    base_interval_sec    INT           NOT NULL,
    current_interval_sec INT           NOT NULL,
    consecutive_failures INT           NOT NULL,
    max_recovery_pages   INT           NOT NULL,
    next_poll_at         DATETIME(6)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_sources_code UNIQUE (code)
);

-- 우리 카테고리, 2단계 (#3)
CREATE TABLE categories
(
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    parent_id BIGINT      NULL,
    name      VARCHAR(50) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_categories_parent_name UNIQUE (parent_id, name),
    CONSTRAINT fk_categories_parent FOREIGN KEY (parent_id) REFERENCES categories (id)
);

-- 소스 카테고리 + 연결 (#3-2). 이름이 아닌 소스의 ID로 식별
CREATE TABLE source_categories
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    source_id    BIGINT       NOT NULL,
    external_id  VARCHAR(50)  NOT NULL,
    name         VARCHAR(100) NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    category_id  BIGINT       NULL,
    last_seen_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_source_categories_external UNIQUE (source_id, external_id),
    CONSTRAINT fk_source_categories_source FOREIGN KEY (source_id) REFERENCES sources (id),
    CONSTRAINT fk_source_categories_category FOREIGN KEY (category_id) REFERENCES categories (id)
);

-- 수집 글 (#2: (source_id, external_id) Unique로 새 글 감지)
CREATE TABLE posts
(
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    source_id          BIGINT        NOT NULL,
    external_id        VARCHAR(50)   NOT NULL,
    title              VARCHAR(500)  NOT NULL,
    price              BIGINT        NULL,
    url                VARCHAR(1000) NOT NULL,
    source_category_id BIGINT        NULL,
    category_id        BIGINT        NOT NULL,
    classified_by      VARCHAR(20)   NOT NULL,
    content_hash       CHAR(64)      NOT NULL,
    posted_at          DATETIME(6)   NULL,
    collected_at       DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_posts_external UNIQUE (source_id, external_id),
    CONSTRAINT fk_posts_source FOREIGN KEY (source_id) REFERENCES sources (id),
    CONSTRAINT fk_posts_source_category FOREIGN KEY (source_category_id) REFERENCES source_categories (id),
    CONSTRAINT fk_posts_category FOREIGN KEY (category_id) REFERENCES categories (id)
);
CREATE INDEX idx_posts_collected_at ON posts (collected_at);

-- 구독 (#3, #12)
CREATE TABLE subscriptions
(
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    user_id          BIGINT        NOT NULL,
    category_id      BIGINT        NULL,
    include_keywords VARCHAR(1000) NOT NULL,
    match_mode       VARCHAR(10)   NOT NULL,
    exclude_keywords VARCHAR(1000) NOT NULL,
    max_price        BIGINT        NULL,
    enabled          BOOLEAN       NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_subscriptions_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_subscriptions_category FOREIGN KEY (category_id) REFERENCES categories (id)
);
CREATE INDEX idx_subscriptions_category ON subscriptions (category_id);

-- 발송 대기열 (#5, #6: (post_id, user_id) Unique로 중복 알림 방지)
CREATE TABLE notification_outbox
(
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    post_id         BIGINT        NOT NULL,
    user_id         BIGINT        NOT NULL,
    subscription_id BIGINT        NOT NULL,
    channel_type    VARCHAR(20)   NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    retry_count     INT           NOT NULL,
    next_attempt_at DATETIME(6)   NOT NULL,
    last_error      VARCHAR(1000) NULL,
    sent_at         DATETIME(6)   NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_outbox_post_user UNIQUE (post_id, user_id),
    CONSTRAINT fk_outbox_post FOREIGN KEY (post_id) REFERENCES posts (id),
    CONSTRAINT fk_outbox_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_outbox_subscription FOREIGN KEY (subscription_id) REFERENCES subscriptions (id)
);
CREATE INDEX idx_outbox_status_next_attempt ON notification_outbox (status, next_attempt_at);

-- 전체 공통 운영 값 (#11)
CREATE TABLE settings
(
    setting_key VARCHAR(100) NOT NULL,
    value       VARCHAR(500) NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (setting_key)
);

-- 스케줄 락 (#4), ShedLock 표준 테이블
CREATE TABLE shedlock
(
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);

-- '기타'는 고정 카테고리 (#3)
INSERT INTO categories (id, parent_id, name) VALUES (1, NULL, '기타');
