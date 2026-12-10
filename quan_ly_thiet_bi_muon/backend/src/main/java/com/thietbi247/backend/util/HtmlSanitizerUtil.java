package com.thietbi247.backend.util;

import com.thietbi247.backend.constant.ErrorCode;
import com.thietbi247.backend.exception.AppException;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Centralized output/input sanitization utility to mitigate Stored & Reflected XSS (CWE-79).
 */
public final class HtmlSanitizerUtil {

    private static final Parser MARKDOWN_PARSER = Parser.builder().build();
    private static final HtmlRenderer SAFE_HTML_RENDERER = HtmlRenderer.builder()
            .escapeHtml(true)
            .sanitizeUrls(true)
            .build();

    private static final Pattern DANGEROUS_BLOCKS = Pattern.compile(
            "(?is)<\\s*(script|style|iframe|object|embed|svg|math|form|meta|link|base)[^>]*>.*?<\\s*/\\s*\\1\\s*>|"
                    + "<\\s*(script|style|iframe|object|embed|svg|math|form|meta|link|base)[^>]*/?>"
    );
    private static final Pattern ALL_HTML_TAGS = Pattern.compile("(?is)<[^>]*>");
    private static final Pattern EVENT_HANDLERS = Pattern.compile("(?i)\\bon[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)");
    private static final Pattern DANGEROUS_SCHEMES = Pattern.compile("(?i)(javascript|vbscript|data\\s*:\\s*text/html|data\\s*:\\s*image/svg\\+xml)\\s*:");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\x7F]");

    private static final Set<String> ALLOWED_HTML_TAGS = Set.of(
            "p", "br", "strong", "b", "em", "i", "ul", "ol", "li",
            "code", "pre", "blockquote", "h1", "h2", "h3", "h4", "h5", "h6", "a"
    );
    private static final Pattern HTML_TAG_TOKEN = Pattern.compile("(?is)<(/?)([a-z0-9]+)([^>]*)>");
    private static final Pattern HREF_ATTR = Pattern.compile("(?is)\\bhref\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))");

    private HtmlSanitizerUtil() {
    }

    /**
     * Sanitizes plain-text fields persisted in database (error reports, notes, reasons, device names, notifications).
     * Strips executable tags, inline JS handlers, dangerous URI schemes and raw angle brackets.
     */
    public static String sanitizePlainText(String input) {
        if (input == null) {
            return null;
        }
        String cleaned = CONTROL_CHARS.matcher(input).replaceAll("");
        cleaned = DANGEROUS_BLOCKS.matcher(cleaned).replaceAll(" ");
        cleaned = ALL_HTML_TAGS.matcher(cleaned).replaceAll(" ");
        cleaned = EVENT_HANDLERS.matcher(cleaned).replaceAll("");
        cleaned = DANGEROUS_SCHEMES.matcher(cleaned).replaceAll("");
        cleaned = cleaned.replace("<", "").replace(">", "");
        cleaned = cleaned.replaceAll("[ \\t]{2,}", " ").trim();
        return cleaned;
    }

    /**
     * Sanitizes a required plain-text field and rejects payloads that become empty after removing XSS vectors.
     */
    public static String sanitizeRequiredPlainText(String input) {
        String cleaned = sanitizePlainText(input);
        if (cleaned == null || cleaned.isBlank()) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }
        return cleaned;
    }

    /**
     * Validates and sanitizes URL fields (such as device image URLs).
     * Allows only http://, https://, or safe relative paths starting with a single '/'.
     */
    public static String sanitizeUrl(String url) {
        if (url == null) {
            return null;
        }
        String cleaned = CONTROL_CHARS.matcher(url).replaceAll("").trim();
        if (cleaned.isEmpty()) {
            return "";
        }
        String normalized = cleaned.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        if (normalized.startsWith("http://") || normalized.startsWith("https://")) {
            return cleaned;
        }
        if (normalized.startsWith("/") && !normalized.startsWith("//") && !normalized.contains("javascript:")) {
            return cleaned;
        }
        return "";
    }

    /**
     * Renders Markdown to strictly allowlisted HTML for ChatBot responses.
     * Step 1: CommonMark escapes raw HTML and sanitizes URLs.
     * Step 2: Allowlist pass removes any non-safe tag/attribute and enforces safe link attributes.
     */
    public static String renderSafeMarkdownToHtml(String markdown) {
        if (markdown == null || markdown.isBlank()) {
            return "";
        }
        String cleanInput = CONTROL_CHARS.matcher(markdown).replaceAll("");
        Node document = MARKDOWN_PARSER.parse(cleanInput);
        String rendered = SAFE_HTML_RENDERER.render(document);
        return sanitizeAllowlistedHtml(rendered);
    }

    public static String sanitizeAllowlistedHtml(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        String withoutDangerous = DANGEROUS_BLOCKS.matcher(html).replaceAll("");
        Matcher matcher = HTML_TAG_TOKEN.matcher(withoutDangerous);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String closing = matcher.group(1);
            String tagName = matcher.group(2).toLowerCase(Locale.ROOT);
            String attrs = matcher.group(3);

            if (!ALLOWED_HTML_TAGS.contains(tagName)) {
                matcher.appendReplacement(result, "");
                continue;
            }
            if ("/".equals(closing)) {
                matcher.appendReplacement(result, "</" + tagName + ">");
                continue;
            }
            if ("br".equals(tagName)) {
                matcher.appendReplacement(result, "<br />");
                continue;
            }
            if ("a".equals(tagName)) {
                String safeHref = extractSafeHref(attrs);
                if (safeHref.isEmpty()) {
                    matcher.appendReplacement(result, "<span>");
                } else {
                    String escapedHref = safeHref.replace("\"", "&quot;");
                    matcher.appendReplacement(result,
                            Matcher.quoteReplacement("<a href=\"" + escapedHref + "\" target=\"_blank\" rel=\"noopener noreferrer\">"));
                }
            } else {
                matcher.appendReplacement(result, "<" + tagName + ">");
            }
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private static String extractSafeHref(String attrs) {
        if (attrs == null || attrs.isBlank()) {
            return "";
        }
        Matcher m = HREF_ATTR.matcher(attrs);
        if (!m.find()) {
            return "";
        }
        String raw = m.group(1) != null ? m.group(1) : (m.group(2) != null ? m.group(2) : m.group(3));
        return sanitizeUrl(raw);
    }
}
