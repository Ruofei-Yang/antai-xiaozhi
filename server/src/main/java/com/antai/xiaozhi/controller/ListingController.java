package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.DuplicateListingException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.PageResult;
import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.controller.dto.CommentVO;
import com.antai.xiaozhi.controller.dto.ListingActionRequests;
import com.antai.xiaozhi.controller.dto.ListingCreateRequest;
import com.antai.xiaozhi.controller.dto.ListingCreateResult;
import com.antai.xiaozhi.controller.dto.ListingQuery;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.controller.dto.StatsVO;
import com.antai.xiaozhi.controller.dto.VisitVO;
import com.antai.xiaozhi.service.ListingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 房源接口层：只做参数接收与结果包装，业务规则全部在 ListingService。
 *
 * 上游：小程序 pages/index、pages/listing/detail；
 * 下游：ListingService（列表/详情/入库/状态/带看/评论/删除）。
 */
@RestController
@RequestMapping("/api/listings")
@RequiredArgsConstructor
public class ListingController {

    private final ListingService listingService;

    /** 房源分页列表：keyword/status 过滤，page/size 由 ListingQuery 统一兜底。 */
    @GetMapping
    public Result<PageResult<ListingVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return Result.ok(listingService.list(ListingQuery.of(keyword, status, page, size)));
    }

    /** 首页统计：总数、在售、今日带看等，交给 ListingService 聚合。 */
    @GetMapping("/stats")
    public Result<StatsVO> stats() {
        return Result.ok(listingService.stats());
    }

    /** 房源详情：不存在时由 ListingService 抛 BAD_PARAM。 */
    @GetMapping("/{id}")
    public Result<ListingVO> detail(@PathVariable Long id) {
        return Result.ok(listingService.detail(id));
    }

    /**
     * 确认入库：解析任务 → 正式房源。
     * 重复房源不抛 500，而是返回 DUPLICATE + 已存在房源 id，前端可直接跳详情。
     */
    @PostMapping
    public Result<ListingCreateResult> create(@RequestBody ListingCreateRequest req) {
        try {
            return Result.ok(listingService.create(req));
        } catch (DuplicateListingException e) {
            return Result.fail(ErrorCode.DUPLICATE, e.getMessage(),
                    new ListingCreateResult(false, e.getExistingId(), e.getCrmNo(), e.getMessage()));
        }
    }

    /** 改状态：私盘/公盘/待确认/淘宝池/已售/暂不推荐，白名单在 ListingService。 */
    @PutMapping("/{id}/status")
    public Result<ListingVO> updateStatus(@PathVariable Long id,
                                          @RequestBody ListingActionRequests.Status req) {
        return Result.ok(listingService.updateStatus(id, req == null ? null : req.status()));
    }

    /** 新增带看记录；count 默认 1，note 最长 200 字。 */
    @PostMapping("/{id}/visits")
    public Result<Void> addVisit(@PathVariable Long id,
                                 @RequestBody(required = false) ListingActionRequests.Visit req) {
        listingService.addVisit(id, req == null ? null : req.count(), req == null ? null : req.note());
        return Result.ok();
    }

    /** 带看历史，按时间倒序。 */
    @GetMapping("/{id}/visits")
    public Result<List<VisitVO>> visits(@PathVariable Long id) {
        return Result.ok(listingService.listVisits(id));
    }

    /** 新增一条房源评论/评价，内容最长 500 字。 */
    @PostMapping("/{id}/comments")
    public Result<Void> addComment(@PathVariable Long id,
                                   @RequestBody ListingActionRequests.Comment req) {
        listingService.addComment(id, req == null ? null : req.content());
        return Result.ok();
    }

    /** 评论列表，按时间倒序。 */
    @GetMapping("/{id}/comments")
    public Result<List<CommentVO>> comments(@PathVariable Long id) {
        return Result.ok(listingService.listComments(id));
    }

    /** 软删除：保留历史数据，同时释放 CRM 编号与查重键。 */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        listingService.delete(id);
        return Result.ok();
    }
}
