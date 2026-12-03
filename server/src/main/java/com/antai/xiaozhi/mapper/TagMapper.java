package com.antai.xiaozhi.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 标签字典与房源标签关系。
 *
 * 上游：MyBatisListingRepository.bindTags；
 * 下游：tag、listing_tag 两张表。
 */
@Mapper
public interface TagMapper {

    /** 按名称查标签 id；不存在返回 null。 */
    @Select("SELECT id FROM tag WHERE name = #{name}")
    Long findId(@Param("name") String name);

    /** 名称唯一；并发首次插入时 IGNORE 掉冲突，随后 findId 仍能拿到 id。 */
    @Insert("INSERT IGNORE INTO tag (name) VALUES (#{name})")
    int insert(@Param("name") String name);

    /** 绑定房源与标签；重复绑定直接忽略。 */
    @Insert("INSERT IGNORE INTO listing_tag (listing_id, tag_id) VALUES (#{listingId}, #{tagId})")
    int bind(@Param("listingId") Long listingId, @Param("tagId") Long tagId);
}