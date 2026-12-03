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

    List<Listing> findPage(@Param("keyword") String keyword,
                           @Param("status") String status,
                           @Param("offset") int offset,
                           @Param("limit") int limit);

    long count(@Param("keyword") String keyword, @Param("status") String status);

    Listing findById(@Param("id") Long id);

    Listing findByDedupeKey(@Param("key") String key);

    Listing findByCrmNo(@Param("crmNo") String crmNo);

    int insert(Listing listing);

    int updateStatus(@Param("id") Long id, @Param("status") String status, @Param("memberId") Long memberId);

    int softDelete(@Param("id") Long id, @Param("memberId") Long memberId);

    int insertVisit(@Param("listingId") Long listingId, @Param("memberId") Long memberId,
                    @Param("count") int count, @Param("note") String note);

    int insertReview(@Param("listingId") Long listingId, @Param("memberId") Long memberId,
                     @Param("content") String content);

    List<VisitVO> findVisits(@Param("listingId") Long listingId);

    List<CommentVO> findComments(@Param("listingId") Long listingId);

    long totalVisits();
}
