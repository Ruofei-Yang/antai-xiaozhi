package com.antai.xiaozhi.controller;

import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.common.Result;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.controller.dto.PosterRenderRequest;
import com.antai.xiaozhi.controller.dto.PosterRenderResult;
import com.antai.xiaozhi.poster.PosterRenderer;
import com.antai.xiaozhi.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 房源清单海报接口。
 *
 * 上游：小程序 create 页选房源后 POST /api/posters/render；
 * 下游：ListingRepository 取房源 → PosterRenderer 直出 PNG → base64 返回。
 */
@RestController
@RequestMapping("/api/posters")
@RequiredArgsConstructor
public class PosterRenderController {

    private static final int MAX_ITEMS = 12;

    private final ListingRepository repository;
    private final PosterRenderer renderer;

    /**
     * 一次生成一张图，里面按条目罗列所有选中的房源。
     * 返回 base64，前端落临时文件后显示、保存。
     */
    @PostMapping("/render")
    public Result<PosterRenderResult> render(@RequestBody PosterRenderRequest req) {
        if (req == null || req.listingIds() == null || req.listingIds().isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择房源");
        }
        // 前端多选可能重复传同一个 id；先去重，避免海报里同一套房出现两行。
        Set<Long> ids = new LinkedHashSet<>();
        for (Long id : req.listingIds()) {
            if (id != null) ids.add(id);
        }
        if (ids.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择房源");
        }
        if (ids.size() > MAX_ITEMS) {
            throw new BizException(ErrorCode.BAD_PARAM, "一次最多 " + MAX_ITEMS + " 条");
        }
        List<ListingVO> list = new ArrayList<>();
        for (Long id : ids) {
            repository.findById(id).ifPresent(list::add);
        }
        if (list.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "房源不存在");
        }
        PosterRenderer.Rendered r = renderer.renderList(list);
        return Result.ok(new PosterRenderResult(
                Base64.getEncoder().encodeToString(r.png()), r.width(), r.height(), list.size()));
    }
}