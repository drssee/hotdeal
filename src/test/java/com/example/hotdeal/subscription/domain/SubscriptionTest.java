package com.example.hotdeal.subscription.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.example.hotdeal.category.domain.Category;

/** 구독 1건이 글 1건에 맞는지 (#3, #12). */
class SubscriptionTest {

    private static final long USER = 1L;
    private static final long DIGITAL = 2L;
    private static final long FOOD = 4L;
    private static final Long ALL_CATEGORIES = null;

    @Nested
    @DisplayName("키워드")
    class KeywordRules {

        @Test
        @DisplayName("띄어쓰기·대소문자가 달라도 맞는다 (에어팟 프로2 ↔ 에어팟프로2)")
        void ignoresSpacingAndCase() {
            Subscription subscription = keywords("에어팟 프로2", MatchMode.ALL);

            assertThat(matches(subscription, post("[쿠팡] 에어팟프로2 (199,000원)", 199_000L, DIGITAL))).isTrue();
            assertThat(matches(keywords("rtx 5080", MatchMode.ALL), post("RTX5080 그래픽카드", null, DIGITAL)))
                    .isTrue();
        }

        @Test
        @DisplayName("ALL(기본)은 키워드가 모두 있어야 한다")
        void all() {
            Subscription subscription = keywords("에어팟, 프로", MatchMode.ALL);

            assertThat(matches(subscription, post("에어팟 프로2", null, DIGITAL))).isTrue();
            assertThat(matches(subscription, post("에어팟 4세대", null, DIGITAL))).isFalse();
        }

        @Test
        @DisplayName("ANY는 키워드가 하나만 있어도 된다")
        void any() {
            Subscription subscription = keywords("에어팟, 버즈", MatchMode.ANY);

            assertThat(matches(subscription, post("갤럭시 버즈3", null, DIGITAL))).isTrue();
            assertThat(matches(subscription, post("소니 헤드폰", null, DIGITAL))).isFalse();
        }

        @Test
        @DisplayName("제외 키워드가 하나라도 있으면 맞지 않는다")
        void exclude() {
            Subscription subscription = new Subscription(USER, DIGITAL, "에어팟", MatchMode.ALL, "중고, 케이스", null);

            assertThat(matches(subscription, post("에어팟 프로2 케이스", null, DIGITAL))).isFalse();
            assertThat(matches(subscription, post("에어팟 프로2", null, DIGITAL))).isTrue();
        }
    }

    @Nested
    @DisplayName("카테고리")
    class CategoryRules {

        @Test
        @DisplayName("구독 카테고리와 글 카테고리가 다르면 맞지 않는다")
        void differentCategory() {
            Subscription subscription = new Subscription(USER, DIGITAL, "사과", MatchMode.ALL, "", null);

            assertThat(matches(subscription, post("부사 사과 3kg", null, FOOD))).isFalse();
        }

        @Test
        @DisplayName("전체 카테고리 구독은 모든 카테고리 글에 키워드로 맞는다")
        void allCategories() {
            Subscription subscription = new Subscription(USER, ALL_CATEGORIES, "사과", MatchMode.ALL, "", null);

            assertThat(matches(subscription, post("부사 사과 3kg", null, FOOD))).isTrue();
        }

        @Test
        @DisplayName("키워드 없이 카테고리만 고른 구독은 그 카테고리 글 전부에 맞는다")
        void categoryOnly() {
            Subscription subscription = new Subscription(USER, FOOD, "", MatchMode.ALL, "", null);

            assertThat(matches(subscription, post("부사 사과 3kg", null, FOOD))).isTrue();
        }

        @Test
        @DisplayName("기타 글은 구독 카테고리를 무시하고 키워드로 맞는다 (#3 기타 글 규칙)")
        void etcPostIgnoresCategory() {
            Subscription subscription = new Subscription(USER, DIGITAL, "에어팟", MatchMode.ALL, "", null);

            assertThat(matches(subscription, post("[뽐뿌] 에어팟 프로2", null, Category.ETC_ID))).isTrue();
        }

        @Test
        @DisplayName("기타 글은 키워드 없는 카테고리 전용 구독에는 가지 않는다 (뽐뿌 글 전부가 가는 것 방지)")
        void etcPostSkipsCategoryOnly() {
            Subscription subscription = new Subscription(USER, FOOD, "", MatchMode.ALL, "", null);

            assertThat(matches(subscription, post("[뽐뿌] 아무 글", null, Category.ETC_ID))).isFalse();
        }

        @Test
        @DisplayName("기타 카테고리를 고른 구독은 키워드가 없어도 기타 글을 받고, 다른 카테고리 글은 받지 않는다")
        void etcSubscription() {
            Subscription subscription = new Subscription(USER, Category.ETC_ID, "", MatchMode.ALL, "", null);

            assertThat(matches(subscription, post("[뽐뿌] 아무 글", null, Category.ETC_ID))).isTrue();
            assertThat(matches(subscription, post("부사 사과", null, FOOD))).isFalse();
        }
    }

    @Nested
    @DisplayName("가격")
    class PriceRules {

        private final Subscription maxPrice = new Subscription(USER, DIGITAL, "에어팟", MatchMode.ALL, "", 200_000L);

        @Test
        @DisplayName("최대 가격 이하면 맞고, 초과하면 맞지 않는다")
        void maxPrice() {
            assertThat(matches(maxPrice, post("에어팟", 200_000L, DIGITAL))).isTrue();
            assertThat(matches(maxPrice, post("에어팟", 200_001L, DIGITAL))).isFalse();
        }

        @Test
        @DisplayName("가격 조건이 있으면 가격을 못 뽑은 글은 보내지 않는다 (#3)")
        void unknownPrice() {
            assertThat(matches(maxPrice, post("에어팟", null, DIGITAL))).isFalse();
        }

        @Test
        @DisplayName("가격 조건이 없으면 가격을 못 뽑은 글도 맞는다")
        void noPriceCondition() {
            assertThat(matches(keywords("에어팟", MatchMode.ALL), post("에어팟", null, DIGITAL))).isTrue();
        }
    }

    private static Subscription keywords(String includeKeywords, MatchMode mode) {
        return new Subscription(USER, ALL_CATEGORIES, includeKeywords, mode, "", null);
    }

    private static MatchablePost post(String title, Long price, long categoryId) {
        return new MatchablePost(1L, title, price, categoryId);
    }

    private static boolean matches(Subscription subscription, MatchablePost post) {
        return subscription.matches(post, post.normalizedTitle());
    }
}
