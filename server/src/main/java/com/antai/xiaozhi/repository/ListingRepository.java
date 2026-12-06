package com.antai.xiaozhi.repository;

import com.antai.xiaozhi.controller.dto.CommentVO;
import com.antai.xiaozhi.controller.dto.ListingQuery;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.controller.dto.VisitVO;

import java.util.List;
import java.util.Optional;

/**
 * 房源存储接口。唯一实现是 MySQL（MyBatisListingRepository）。
 * Service 只认这个接口，换存储时业务代码不用动。
 */
public interface ListingRepository {

    // -------- 读 --------
    List<ListingVO> findPage(ListingQuery q);

    long count(ListingQuery q);

    Optional<ListingVO> findById(Long id);

    Optional<ListingVO> findByDedupeKey(String dedupeKey);

    Optional<ListingVO> findByCrmNo(String crmNo);

    // -------- 写 --------
    // 返回带自增 id / 标签 / 数据库时间的完整 VO
    ListingVO save(ListingVO vo, Long memberId);

    void updateStatus(Long id, String status, Long memberId);

    void delete(Long id, Long memberId);

    void addVisit(Long listingId, Long memberId, int count, String note);

    void addComment(Long listingId, Long memberId, String content);

    List<VisitVO> findVisits(Long listingId);

    List<CommentVO> findComments(Long listingId);

    long totalVisits();
}
