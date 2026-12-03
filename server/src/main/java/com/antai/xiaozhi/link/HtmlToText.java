package com.antai.xiaozhi.link;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * 极简 HTML → 文本。
 *
 * 局限：复杂页面（script 里塞 JSON、内联样式）会漏内容，
 * 后面接大模型时可以换成 Jsoup 或 readability。
 */
@Component
public class HtmlToText {

    private static final String LF = String.valueOf((char) 10);
    private static final String QUOTE = String.valueOf((char) 34);
    private static final String APOS = String.valueOf((char) 39);

    private static final Pattern SCRIPT = Pattern.compile("<script[^>]*>.*?</script>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern STYLE = Pattern.compile("<style[^>]*>.*?</style>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern COMMENT = Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern BR = Pattern.compile("<(br|/p|/div|/li|/h[1-6])[^>]*>",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG = Pattern.compile("<[^>]*>");
    private static final Pattern SPACES = Pattern.compile("[ ]+");
    private static final Pattern BLANK_LINES = Pattern.compile("[ ]*[" + LF + "][ ]*");

    /** 去脚本/样式/注释 → 块级标签转换行 → 去标签 → 解码实体 → 压缩空白。 */
    public String convert(String html) {
        if (html == null) return "";
        String s = html;
        s = SCRIPT.matcher(s).replaceAll(" ");
        s = STYLE.matcher(s).replaceAll(" ");
        s = COMMENT.matcher(s).replaceAll(" ");
        s = BR.matcher(s).replaceAll(LF);
        s = TAG.matcher(s).replaceAll(" ");
        s = decodeEntities(s);
        s = SPACES.matcher(s).replaceAll(" ");
        s = BLANK_LINES.matcher(s).replaceAll(LF);
        return s.trim();
    }

    /** 只处理最常见的 6 个实体，够房源页使用；更多实体交给后续 Jsoup。 */
    private String decodeEntities(String s) {
        return s.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", QUOTE)
                .replace("&#39;", APOS);
    }
}