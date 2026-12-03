package com.antai.xiaozhi.common;

/** 房源去重键的唯一实现：小区|座栋|单元|房号。前端、解析、入库都用它。 */
public final class ListingKey {

    /** 工具类，禁止实例化。 */
    private ListingKey() {
    }

    /** 小区或房号缺一不可；缺了返回 null，表示“这条房源不可去重”。 */
    public static String of(String community, String building, String unit, String roomNo) {
        if (community == null || community.isBlank() || roomNo == null || roomNo.isBlank()) {
            return null;
        }
        return community.trim() + "|" + nz(building) + "|" + nz(unit) + "|" + roomNo.trim();
    }

    /** null 当空串，避免拼接出 "null"。 */
    private static String nz(String s) {
        return s == null ? "" : s.trim();
    }
}