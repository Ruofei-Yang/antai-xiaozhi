package com.antai.xiaozhi.common;

/** 命中去重：返回已有房源 id，让前端直接跳过去 */
public class DuplicateListingException extends RuntimeException {

    private final Long existingId;
    private final String crmNo;

    /** 带上已有房源 id/编号，前端可直接跳详情。 */
    public DuplicateListingException(String msg, Long existingId, String crmNo) {
        super(msg);
        this.existingId = existingId;
        this.crmNo = crmNo;
    }

    /** 已有房源主键。 */
    public Long getExistingId() {
        return existingId;
    }

    /** 已有房源 CRM 编号。 */
    public String getCrmNo() {
        return crmNo;
    }
}