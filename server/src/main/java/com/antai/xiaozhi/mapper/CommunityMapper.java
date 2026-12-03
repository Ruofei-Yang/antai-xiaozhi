package com.antai.xiaozhi.mapper;

import com.antai.xiaozhi.entity.Community;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 小区字典：房源入库前先把「区/商圈/小区」落成 community_id。
 *
 * 上游：MyBatisListingRepository.ensureCommunity；
 * 下游：community 表（district+area+name 逻辑唯一）。
 */
@Mapper
public interface CommunityMapper {

    /** 按区/商圈/小区查 id；查不到返回 null，由调用方决定是否插入。 */
    @Select("SELECT id FROM community WHERE district = #{district} AND area = #{area} AND name = #{name}")
    Long findId(@Param("district") String district, @Param("area") String area, @Param("name") String name);

    /** 新增小区并回填自增 id；并发插入由调用方捕获唯一键异常后重查。 */
    @Insert("INSERT INTO community (district, area, name) VALUES (#{district}, #{area}, #{name})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Community community);
}