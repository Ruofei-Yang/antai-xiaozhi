package com.antai.xiaozhi.service;

import com.antai.xiaozhi.ai.StyleCopy;
import com.antai.xiaozhi.common.BizException;
import com.antai.xiaozhi.common.ErrorCode;
import com.antai.xiaozhi.controller.dto.ListingVO;
import com.antai.xiaozhi.controller.dto.PosterBatchRequest;
import com.antai.xiaozhi.controller.dto.PosterBatchResult;
import com.antai.xiaozhi.repository.ListingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 批量海报数据：一次请求 = N 条房源的文案 + 渲染参数。
 *
 * 上游：PosterController /api/posters/batch（前端当前未调用，保留兼容）；
 * 下游：ListingRepository 取一次 → CopywritingService.generate 生成文案 → 返回给客户端画图。
 *
 * 底图固定为 null：海报改由 PosterRenderer 服务端直出，不再调用付费生图。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PosterService {

    private static final int MAX_ITEMS = 12;
    private static final String DEFAULT_TEMPLATE = "tpl_blue_flat_v1";

    private final ListingRepository repository;
    private final CopywritingService copywritingService;

    /**
     * 批量取数：一次查库 + 一次文案生成，按请求顺序返回；缺失房源单独标 failed。
     * 前端当前未调用，保留给旧版海报编辑页。
     */
    public PosterBatchResult batch(PosterBatchRequest req) {
        if (req == null || req.listingIds() == null || req.listingIds().isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "请选择房源");
        }
        if (req.listingIds().size() > MAX_ITEMS) {
            throw new BizException(ErrorCode.BAD_PARAM, "一次最多 " + MAX_ITEMS + " 条");
        }
        List<String> styles = (req.styles() == null || req.styles().isEmpty())
                ? List.of("moments") : req.styles();

        // 先一次性把房源查出来，文案服务和后面的渲染参数共用，避免每条查两遍。
        Map<Long, ListingVO> byId = new LinkedHashMap<>();
        for (Long id : new LinkedHashSet<>(req.listingIds())) {
            if (id == null) continue;
            repository.findById(id).ifPresent(v -> byId.put(id, v));
        }
        if (byId.isEmpty()) {
            throw new BizException(ErrorCode.BAD_PARAM, "房源不存在");
        }

        Map<Long, Map<String, StyleCopy>> copies =
                copywritingService.generateFor(new ArrayList<>(byId.values()), styles);

        List<PosterBatchResult.Item> items = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(req.listingIds())) {
            if (id == null) continue;
            ListingVO v = byId.get(id);
            if (v == null) {
                items.add(new PosterBatchResult.Item(id, "failed", null, null, "房源不存在"));
                continue;
            }
            Map<String, StyleCopy> c = copies.get(id);
            if (c == null || c.isEmpty()) {
                items.add(new PosterBatchResult.Item(id, "failed", null, render(v), "文案生成失败"));
                continue;
            }
            items.add(new PosterBatchResult.Item(id, "ok", c, render(v), null));
        }

        return new PosterBatchResult(
                req.templateId() == null || req.templateId().isBlank() ? DEFAULT_TEMPLATE : req.templateId(),
                null, items);
    }

    /** 渲染所需的数据都在这里算好，客户端只负责画。 */
    private Map<String, Object> render(ListingVO v) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("locText", buildLoc(v));
        r.put("priceText", v.dealType() != null && v.dealType().contains("租")
                ? (v.rentPrice() == null ? "" : v.rentPrice() + " 元/月")
                : (v.salePrice() == null ? "" : v.salePrice() + " 万"));
        r.put("unitPriceText", v.unitPrice() == null ? "" : v.unitPrice() + " 元/㎡");
        r.put("layoutText", v.rooms() == null ? ""
                : v.rooms() + "室" + nz(v.halls()) + "厅" + (v.baths() == null ? "" : v.baths() + "卫"));
        r.put("areaText", v.area() == null ? "" : v.area() + " ㎡");
        r.put("floorText", v.floor() == null ? "" : v.floor() + "/" + (v.floorTotal() == null ? "?" : v.floorTotal()) + " 层");
        r.put("orientation", nz(v.orientation()));
        r.put("decoration", nz(v.decoration()));
        r.put("tags", v.tagNames() == null ? List.of() : v.tagNames());
        return r;
    }

    /** 位置短句：区域 + 小区 + 座栋/单元/房号，空字段自动跳过。 */
    private String buildLoc(ListingVO v) {
        StringBuilder sb = new StringBuilder();
        if (v.district() != null) sb.append(v.district()).append(" ");
        if (v.communityName() != null) sb.append(v.communityName()).append(" ");
        if (v.building() != null) sb.append(v.building());
        if (v.unit() != null) sb.append(v.unit());
        if (v.roomNo() != null) sb.append(v.roomNo());
        return sb.toString().trim();
    }

    /** 任意对象转展示字符串，null → 空串。 */
    private String nz(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}