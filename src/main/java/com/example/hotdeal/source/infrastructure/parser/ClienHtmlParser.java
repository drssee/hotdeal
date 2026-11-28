package com.example.hotdeal.source.infrastructure.parser;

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
 * 클리앙 알뜰구매 목록. 일반 글 행만 {@code data-role="list-row"}가 붙어 있어 공지는 자연히 빠진다.
 * 제목은 화면에서 잘릴 수 있어 title 속성(전체 제목)을 쓴다.
 */
@Component
public class ClienHtmlParser implements PostListParser {

    private static final String SOURCE_CODE = "CLIEN";
    private static final String POST_URL_PREFIX = "https://www.clien.net/service/board/jirum/";

    private static final Pattern CATEGORY_ID = Pattern.compile("[?&]category=(\\d+)");

    @Override
    public String sourceCode() {
        return SOURCE_CODE;
    }

    /** 클리앙은 페이지를 0부터 센다 (po=1 이 2페이지, 실제 확인). */
    @Override
    public Optional<String> pageUrl(String firstPageUrl, int page) {
        return Optional.of(PostListParser.withQueryParam(firstPageUrl, "po", page - 1));
    }

    @Override
    public List<ParsedPost> parse(String body) {
        List<Element> rows = Jsoup.parse(body).select("div.list_item[data-role=list-row]");
        if (rows.isEmpty()) {
            throw new SourceParseException("클리앙 목록에서 글 행을 찾을 수 없음");
        }
        List<ParsedPost> posts = new ArrayList<>();
        for (Element row : rows) {
            String postNo = row.attr("data-board-sn");
            if (postNo.isBlank()) {
                throw new SourceParseException("클리앙 글번호(data-board-sn) 없음");
            }
            String title = HtmlParsing.requireFirst(row, "span.list_subject", SOURCE_CODE).attr("title").strip();
            Element categoryLink = row.selectFirst(".keyword a.icon_keyword");
            String categoryId = HtmlParsing.optionalGroup(CATEGORY_ID, categoryLink, "href");
            String categoryName = categoryLink == null ? null : categoryLink.text().strip();
            String timestamp = HtmlParsing.requireFirst(row, "span.timestamp", SOURCE_CODE).text();
            posts.add(new ParsedPost(postNo, title, PriceExtractor.extract(title), POST_URL_PREFIX + postNo,
                    categoryId, categoryName, SiteTime.fromFull(timestamp)));
        }
        return posts;
    }
}
