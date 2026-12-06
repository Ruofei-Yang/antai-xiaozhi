package com.antai.xiaozhi.mapper;

import com.antai.xiaozhi.controller.dto.CommentVO;
import com.antai.xiaozhi.controller.dto.VisitVO;
import com.antai.xiaozhi.entity.Listing;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 房源相关 SQL。语句在 resources/mapper/ListingMapper.xml */
@Mapper
public interface ListingMapper {

    // keyword 同时模糊匹配小区/房号/CRM；offset/limit 已由 Repository 算好
    List<Listing> findPage(@Param("keyword") String keyword,
                           @Param("status") String status,
                           @Param("offset") int offset,
                           @Param("limit") int limit);

    // 与 findPage 同一套 where，只换 select count(*)
    long count(@Param("keyword") String keyword, @Param("status") String status);

    // 以下查询都在 SQL 里过滤 deleted_at IS NULL
    Listing findById(@Param("id") Long id);

    Listing findByDedupeKey(@Param("key") String key);

    Listing findByCrmNo(@Param("crmNo") String crmNo);

    // 插入后 MyBatis 会把自增 id 回填到 listing.id
    int insert(Listing listing);

    // 同时写 updated_by/updated_at；status 的白名单校验在 Service
    int updateStatus(@Param("id") Long id, @Param("status") String status, @Param("memberId") Long memberId);

    // 只写 deleted_at；schema 里的生成列会让 crm_no/dedupe_key 唯一索引自动失效
    int softDelete(@Param("id") Long id, @Param("memberId") Long memberId);

    // visit_date 用数据库 CURDATE()，不信任客户端时间
    int insertVisit(@Param("listingId") Long listingId, @Param("memberId") Long memberId,
                    @Param("count") int count, @Param("note") String note);

    int insertReview(@Param("listingId") Long listingId, @Param("memberId") Long memberId,
                     @Param("content") String content);

    // 带看/评价列表都按时间倒序
    List<VisitVO> findVisits(@Param("listingId") Long listingId);

    List<CommentVO> findComments(@Param("listingId") Long listingId);

    // 全团队带看客户人次，用于首页统计
    long totalVisits();
}
