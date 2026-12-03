package com.antai.xiaozhi.mapper;

import com.antai.xiaozhi.entity.Member;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 门店成员表：登录时按 openid 找人，鉴权时按 id 查最新状态。
 *
 * 上游：AuthService、AuthInterceptor；
 * 下游：member 表。
 */
@Mapper
public interface MemberMapper {

    /** 微信登录：openid 唯一，查不到说明还没被店长开通。 */
    @Select("SELECT * FROM member WHERE openid = #{openid}")
    Member findByOpenid(@Param("openid") String openid);

    /** 鉴权/当前用户：每次请求都查一次，保证停用能立即生效。 */
    @Select("SELECT * FROM member WHERE id = #{id}")
    Member findById(@Param("id") Long id);
}