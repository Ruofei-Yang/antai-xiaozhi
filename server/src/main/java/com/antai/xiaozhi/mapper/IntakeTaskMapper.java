package com.antai.xiaozhi.mapper;

import com.antai.xiaozhi.entity.IntakeTask;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * intake_task 的读写。
 *
 * 上游：IntakeService 落任务、查缓存、取详情、确认入库；
 * 下游：MySQL intake_task 表。
 *
 * 所有“按客户端 id 查”的方法都带 member_id，避免不同用户同 reqId 串数据。
 */
@Mapper
public interface IntakeTaskMapper {

    @Insert("INSERT INTO intake_task (task_id, req_id, member_id, input_type, raw_text, model, status, parsed_json) "
            + "VALUES (#{taskId}, #{reqId}, #{memberId}, #{inputType}, #{rawText}, #{model}, #{status}, #{parsedJson})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(IntakeTask task);

    @Select("SELECT * FROM intake_task WHERE task_id = #{taskId} AND member_id = #{memberId}")
    IntakeTask findByTaskId(@Param("taskId") String taskId, @Param("memberId") Long memberId);

    @Select("SELECT * FROM intake_task WHERE req_id = #{reqId} AND member_id = #{memberId} "
            + "ORDER BY id DESC LIMIT 1")
    IntakeTask findByReqId(@Param("reqId") String reqId, @Param("memberId") Long memberId);

    /**
     * 只允许“未确认”的任务确认一次；第二次更新 0 行，ListingService 的 @Transactional 会回滚，
     * 防止同一个解析任务重复生成房源。
     */
    @Update("UPDATE intake_task SET status = 'confirmed', listing_id = #{listingId}, confirmed_at = NOW() "
            + "WHERE task_id = #{taskId} AND member_id = #{memberId} AND status <> 'confirmed'")
    int markConfirmed(@Param("taskId") String taskId, @Param("listingId") Long listingId,
                      @Param("memberId") Long memberId);
}