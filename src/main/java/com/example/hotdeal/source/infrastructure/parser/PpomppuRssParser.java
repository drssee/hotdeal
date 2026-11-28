package com.example.hotdeal.source.infrastructure.parser;

import java.io.StringReader;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.example.hotdeal.source.domain.ParsedPost;
import com.example.hotdeal.source.domain.PriceExtractor;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.io.FeedException;
import com.rometools.rome.io.SyndFeedInput;

/** 뽐뿌 RSS. 카테고리 정보가 없어 항상 `기타`로 분류된다 (#17). */
@Component
public class PpomppuRssParser implements PostListParser {

    private static final String SOURCE_CODE = "PPOMPPU";

    // 링크 예: view.php?id=ppomppu&no=752546
    private static final Pattern POST_NO = Pattern.compile("[?&]no=(\\d+)");

    @Override
    public String sourceCode() {
        return SOURCE_CODE;
    }

    @Override
    public List<ParsedPost> parse(String body) {
        SyndFeed feed;
        try {
            feed = new SyndFeedInput().build(new StringReader(body));
        } catch (FeedException | IllegalArgumentException e) {
            throw new SourceParseException("뽐뿌 RSS를 읽을 수 없음", e);
        }
        List<ParsedPost> posts = new ArrayList<>();
        for (SyndEntry entry : feed.getEntries()) {
            String title = entry.getTitle().strip();
            String url = entry.getLink();
            Matcher postNo = POST_NO.matcher(url);
            if (!postNo.find()) {
                throw new SourceParseException("뽐뿌 글번호를 찾을 수 없음: " + url);
            }
            Instant postedAt = entry.getPublishedDate() == null ? null : entry.getPublishedDate().toInstant();
            posts.add(new ParsedPost(postNo.group(1), title, PriceExtractor.extract(title), url,
                    null, null, postedAt));
        }
        return posts;
    }
}
