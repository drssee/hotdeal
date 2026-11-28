package com.example.hotdeal.source.infrastructure.parser;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.source.domain.PriceExtractor;
import com.example.hotdeal.source.domain.SiteTime;

/**
 * 루리웹 핫딜 모바일 목록. PC 목록은 제목을 잘라서 보여줘 키워드·가격을 놓치므로 모바일 페이지를 쓴다.
 * 공지·광고·BEST(일반 글의 중복 노출) 행은 제외하고 일반 글({@code default_list})만 읽는다. */
@Component
public class RuliwebHtmlParser implements PostListParser {

    private static final String SOURCE_CODE = "RULIWEB";
    private static final String POST_URL_PREFIX = "https://bbs.ruliweb.com/market/board/1020/read/";

    private static final Pattern POST_NO = Pattern.compile("/read/(\\d+)");
    private static final Pattern CATEGORY_ID = Pattern.compile("[?&]cate=(\\d+)");

    private final Clock clock;

    public RuliwebHtmlParser(Clock clock) {
        this.clock = clock;
    }

    @Override
    public String sourceCode() {
        return SOURCE_CODE;
    }

    @Override
    public Optional<String> pageUrl(String firstPageUrl, int page) {
        return Optional.of(PostListParser.withQueryParam(firstPageUrl, "page", page));
    }

    @Override
    public List<ParsedPost> parse(String body) {
        // 일반 글 사이에 같은 클래스의 광고 자리 행이 끼어 있어 글 링크가 있는 행만 고른다
        List<Element> rows = Jsoup.parse(body).select("tr.table_body.default_list:has(a.subject_link)");
        if (rows.isEmpty()) {
            throw new SourceParseException("루리웹 목록에서 글 행을 찾을 수 없음");
        }
        List<ParsedPost> posts = new ArrayList<>();
        for (Element row : rows) {
            Element link = HtmlParsing.requireFirst(row, "a.subject_link", SOURCE_CODE);
            String postNo = HtmlParsing.requireGroup(POST_NO, link.attr("href"), SOURCE_CODE);
            String title = link.text().strip();
            Element categoryLabel = row.selectFirst("a.cate_label");
            String categoryId = HtmlParsing.optionalGroup(CATEGORY_ID, categoryLabel, "href");
            // 모바일 목록은 카테고리를 "[취미용품]"처럼 괄호로 감싸 보여준다
            String categoryName = null;
            if (categoryLabel != null) {
                categoryName = categoryLabel.text().strip();
                if (categoryName.startsWith("[") && categoryName.endsWith("]")) {
                    categoryName = categoryName.substring(1, categoryName.length() - 1).strip();
                }
            }
            String time = HtmlParsing.requireFirst(row, "span.time", SOURCE_CODE).text();
            posts.add(new ParsedPost(postNo, title, PriceExtractor.extract(title), POST_URL_PREFIX + postNo,
                    categoryId, categoryName, SiteTime.fromHourMinute(time, clock)));
        }
        return posts;
    }
}
