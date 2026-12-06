package com.antai.xiaozhi.repository;

import com.antai.xiaozhi.common.ListingKey;
import com.antai.xiaozhi.controller.dto.CommentVO;
import com.antai.xiaozhi.controller.dto.ListingQuery;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.controller.dto.VisitVO;
import com.antai.xiaozhi.entity.Community;
import com.antai.xiaozhi.entity.Listing;
import com.antai.xiaozhi.mapper.CommunityMapper;
import com.antai.xiaozhi.mapper.ListingMapper;
import com.antai.xiaozhi.mapper.TagMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;

/**
 * 唯一的房源存储实现：全部读写都落在 MySQL。
 *
 * 上游：ListingService；
 * 下游：ListingMapper / CommunityMapper / TagMapper。
 *
 * 小区走字典表（找不到就建），标签走字典表 + 关联表；
 * 这两个“字典”都可能被并发首次插入，唯一键冲突后重查即可，不能直接失败。
 */
@Repository
@RequiredArgsConstructor
public class MyBatisListingRepository implements ListingRepository {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ListingMapper listingMapper;
    private final CommunityMapper communityMapper;
    private final TagMapper tagMapper;

    /** 分页列表：SQL 已带带看数/标签子查询，这里只做 Entity→VO。 */
    @Override
    public List<ListingVO> findPage(ListingQuery q) {
        // 列表 SQL 里每行还带两个相关子查询（带看数/标签），数据量大时再改聚合 JOIN。
        int offset = (q.page() - 1) * q.size();
        List<ListingVO> out = new ArrayList<>();
        for (Listing l : listingMapper.findPage(q.keyword(), q.status(), offset, q.size())) {
            out.add(toVO(l));
        }
        return out;
    }

    /** 与 findPage 同一套 where，保证 total 和列表一致。 */
    @Override
    public long count(ListingQuery q) {
        return listingMapper.count(q.keyword(), q.status());
    }

    /** 主键查详情；软删的记录在 SQL 里已过滤。 */
    @Override
    public Optional<ListingVO> findById(Long id) {
        return Optional.ofNullable(listingMapper.findById(id)).map(this::toVO);
    }

    /** 去重键查询；空键直接返回 empty，避免全表匹配。 */
    @Override
    public Optional<ListingVO> findByDedupeKey(String dedupeKey) {
        if (dedupeKey == null || dedupeKey.isBlank()) return Optional.empty();
        return Optional.ofNullable(listingMapper.findByDedupeKey(dedupeKey)).map(this::toVO);
    }

    /** CRM 编号查询；空编号直接返回 empty。 */
    @Override
    public Optional<ListingVO> findByCrmNo(String crmNo) {
        if (crmNo == null || crmNo.isBlank()) return Optional.empty();
        return Optional.ofNullable(listingMapper.findByCrmNo(crmNo)).map(this::toVO);
    }

    /** 入库：小区字典 → 房源主表 → 标签关联 → 回读完整 VO（带 id/标签/时间）。 */
    @Override
    public ListingVO save(ListingVO vo, Long memberId) {
        // 顺序：小区字典 → 房源主表 → 标签关联 → 回读完整 VO。
        Long communityId = ensureCommunity(vo.district(), vo.areaName(), vo.communityName());

        Listing l = new Listing();
        l.setCrmNo(blankToNull(vo.crmNo()));
        l.setDealType(vo.dealType());
        l.setPropertyType(vo.propertyType());
        l.setStatus(vo.status());
        l.setCommunityId(communityId);
        l.setBuilding(vo.building());
        l.setUnit(vo.unit());
        l.setRoomNo(vo.roomNo());
        l.setFloor(vo.floor());
        l.setFloorTotal(vo.floorTotal());
        l.setRooms(vo.rooms());
        l.setHalls(vo.halls());
        l.setBaths(vo.baths());
        l.setBalconies(vo.balconies());
        l.setArea(vo.area());
        l.setOrientation(vo.orientation());
        l.setDecoration(vo.decoration());
        l.setPropertyNature(vo.propertyNature());
        l.setSalePrice(vo.salePrice());
        l.setRentPrice(vo.rentPrice());
        l.setUnitPrice(vo.unitPrice());
        l.setRemark(vo.remark());
        // 去重键在这里统一生成，避免 service/脚本各拼一套格式导致查重失效
        l.setDedupeKey(ListingKey.of(vo.communityName(), vo.building(), vo.unit(), vo.roomNo()));
        l.setCreatedBy(memberId);
        l.setUpdatedBy(memberId);

        listingMapper.insert(l);
        bindTags(l.getId(), vo.tagNames());
        // 插入后再查一次：id、created_at、标签、带看统计都以数据库为准
        return findById(l.getId()).orElseThrow();
    }

    /** 改状态：团队共享房源，不限制 created_by。 */
    @Override
    public void updateStatus(Long id, String status, Long memberId) {
        listingMapper.updateStatus(id, status, memberId);
    }

    /** 软删：只写 deleted_at，生成列会让唯一键自动释放。 */
    @Override
    public void delete(Long id, Long memberId) {
        listingMapper.softDelete(id, memberId);
    }

    /** 记一次带看，并写入备注。 */
    @Override
    public void addVisit(Long listingId, Long memberId, int count, String note) {
        listingMapper.insertVisit(listingId, memberId, count, note);
    }

    /** 写一条房源评价。 */
    @Override
    public void addComment(Long listingId, Long memberId, String content) {
        listingMapper.insertReview(listingId, memberId, content);
    }

    /** 带看记录列表，按时间倒序（SQL 保证）。 */
    @Override
    public List<VisitVO> findVisits(Long listingId) {
        return listingMapper.findVisits(listingId);
    }

    /** 评价列表，按时间倒序（SQL 保证）。 */
    @Override
    public List<CommentVO> findComments(Long listingId) {
        return listingMapper.findComments(listingId);
    }

    /** 团队总带看数，个人页统计用。 */
    @Override
    public long totalVisits() {
        return listingMapper.totalVisits();
    }

    // ---------------- 内部 ----------------

    /** 小区字典：先查后插；并发插入撞唯一键时重查，避免整个入库失败。 */
    private Long ensureCommunity(String district, String area, String name) {
        // 空区/片区统一成空串（不是 null），唯一索引才能稳定命中
        String d = district == null ? "" : district.trim();
        String a = area == null ? "" : area.trim();
        String n = name.trim();
        Long id = communityMapper.findId(d, a, n);
        if (id != null) {
            return id;
        }
        Community c = new Community();
        c.setDistrict(d);
        c.setArea(a);
        c.setName(n);
        try {
            communityMapper.insert(c);
            return c.getId();
        } catch (DuplicateKeyException e) {
            Long existing = communityMapper.findId(d, a, n);
            if (existing == null) {
                throw e;
            }
            return existing;
        }
    }

    /** 标签字典：名称去重后逐个拿 id，再写关联；关联表用 INSERT IGNORE 保证幂等。 */
    private void bindTags(Long listingId, List<String> tagNames) {
        if (tagNames == null || tagNames.isEmpty()) {
            return;
        }
        for (String raw : new LinkedHashSet<>(tagNames)) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String name = raw.trim();
            Long tagId = tagMapper.findId(name);
            if (tagId == null) {
                tagMapper.insert(name);
                tagId = tagMapper.findId(name);
            }
            if (tagId != null) {
                tagMapper.bind(listingId, tagId);
            }
        }
    }

    /** Entity → API VO：把 GROUP_CONCAT 的标签串拆成数组，时间统一格式化。 */
    private ListingVO toVO(Listing l) {
        List<String> tags = l.getTagNames() == null || l.getTagNames().isBlank()
                ? List.of()
                : Arrays.stream(l.getTagNames().split(",")).map(String::trim)
                .filter(s -> !s.isEmpty()).toList();
        return new ListingVO(
                l.getId(), l.getCrmNo(), l.getDealType(), l.getPropertyType(), l.getStatus(),
                l.getDistrict(), l.getAreaName(), l.getCommunityName(),
                l.getBuilding(), l.getUnit(), l.getRoomNo(),
                l.getFloor(), l.getFloorTotal(), l.getRooms(), l.getHalls(), l.getBaths(), l.getBalconies(),
                l.getArea(), l.getOrientation(), l.getDecoration(), l.getPropertyNature(),
                l.getSalePrice(), l.getUnitPrice(), l.getRentPrice(), l.getRemark(),
                l.getVisitCount() == null ? 0 : l.getVisitCount(), tags,
                l.getUpdatedAt() == null ? "" : l.getUpdatedAt().format(TS));
    }

    /** 空白字符串按 null 存，避免 MySQL 里出现 "" 和 NULL 两种空值。 */
    private String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}