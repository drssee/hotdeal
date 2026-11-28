package com.example.hotdeal.source.infrastructure.parser;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;

import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.source.domain.SiteTime;

/**
 * 에펨코리아 핫딜 목록(웹진형 위젯). 상단 표의 공지·인기글은 읽지 않는다.
 * 쇼핑몰·가격이 별도 칸으로 나와 있어 제목 추출 대신 그 칸을 쓴다. 제목은 다른 소스와 맞춰 "[쇼핑몰] 상품명".
 */
@Component
public class FmkoreaHtmlParser implements PostListParser {

    private static final String SOURCE_CODE = "FMKOREA";
    private static final String POST_URL_PREFIX = "https://www.fmkorea.com/";

    private static final Pattern POST_NO = Pattern.compile("^/(\\d+)$");
    private static final Pattern CATEGORY_ID = Pattern.compile("[?&]category=(\\d+)");
    private static final Pattern WON_PRICE = Pattern.compile("^(\\d{1,3}(?:,\\d{3})+|\\d+)원$");
    private static final String FREE = "무료";

    // 쇼핑몰 / 가격 / 배송 순서
    private static final int SHOP_INDEX = 0;
    private static final int PRICE_INDEX = 1;

    private final Clock clock;

    public FmkoreaHtmlParser(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String sourceCode() {
        return SOURCE_CODE;
    }

    /** 확인 필요: 2페이지 주소 형식은 차단 중이라 실제 응답으로 확인하지 못했다 (일반적인 ?page=n 형식). */
    @Override
    public Optional<String> pageUrl(String firstPageUrl, int page) {
        return Optional.of(PostListParser.withQueryParam(firstPageUrl, "page", page));
    }

    @Override
    public List<ParsedPost> parse(String body) {
        List<Element> items = Jsoup.parse(body).select("div.fm_best_widget li.li");
        if (items.isEmpty()) {
            throw new SourceParseException("펨코 목록에서 글을 찾을 수 없음 (차단 페이지일 수 있음)");
        }
        List<ParsedPost> posts = new ArrayList<>();
        for (Element item : items) {
            Element link = HtmlParsing.requireFirst(item, "h3.title a", SOURCE_CODE);
            String postNo = HtmlParsing.requireGroup(POST_NO, link.attr("href"), SOURCE_CODE);
            String name = HtmlParsing.requireFirst(link, "span.ellipsis-target", SOURCE_CODE).text().strip();
            Elements info = item.select(".hotdeal_info a.strong");
            String title = info.size() > SHOP_INDEX
                    ? "[" + info.get(SHOP_INDEX).text().strip() + "] " + name
                    : name;
            Long price = info.size() > PRICE_INDEX ? parsePrice(info.get(PRICE_INDEX).text()) : null;
            Element categoryLink = item.selectFirst("span.category a");
            String categoryId = HtmlParsing.optionalGroup(CATEGORY_ID, categoryLink, "href");
            String categoryName = categoryLink == null ? null : categoryLink.text().strip();
            String regdate = HtmlParsing.requireFirst(item, "span.regdate", SOURCE_CODE).ownText();
            posts.add(new ParsedPost(postNo, title, price, POST_URL_PREFIX + postNo, categoryId, categoryName,
                    SiteTime.fromHourMinute(regdate, clock)));
        }
        return posts;
    }

    /** "30,700원" → 30700, "무료" → 0, 그 외("다양", "$349")는 확실하지 않아 null. */
    static Long parsePrice(String text) {
        String value = text.strip();
        if (value.equals(FREE)) {
            return 0L;
        }
        var matcher = WON_PRICE.matcher(value);
        return matcher.matches() ? Long.parseLong(matcher.group(1).replace(",", "")) : null;
    }
}
