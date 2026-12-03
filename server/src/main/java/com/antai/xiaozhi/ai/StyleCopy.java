package com.antai.xiaozhi.ai;

import java.util.List;

/** 一种文风的文案：正文 + 卖点 */
public record StyleCopy(String body, List<String> points) {
}
