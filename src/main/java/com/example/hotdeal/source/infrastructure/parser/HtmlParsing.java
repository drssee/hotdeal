package com.example.hotdeal.source.infrastructure.parser;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jsoup.nodes.Element;

/** HTML 파서 공통. 필수 값이 없으면 사이트 구조가 바뀐 것이므로 조용히 넘기지 않고 예외를 낸다. */
final class HtmlParsing {

    private HtmlParsing() {
    }

    static Element requireFirst(Element parent, String cssQuery, String sourceCode) {
        Element found = parent.selectFirst(cssQuery);
        if (found == null) {
            throw new SourceParseException(sourceCode + " 목록 구조 변경 의심: '" + cssQuery + "' 없음");
        }
        return found;
    }

    static String requireGroup(Pattern pattern, String text, String sourceCode) {
        Matcher matcher = pattern.matcher(text);
        if (!matcher.find()) {
            throw new SourceParseException(sourceCode + " 값 형식 변경 의심: " + pattern + " / " + text);
        }
        return matcher.group(1);
    }

    /** 선택 값(카테고리 등). 없으면 null. */
    static String optionalGroup(Pattern pattern, Element element, String attribute) {
        if (element == null) {
            return null;
        }
        Matcher matcher = pattern.matcher(element.attr(attribute));
        return matcher.find() ? matcher.group(1) : null;
    }
}
