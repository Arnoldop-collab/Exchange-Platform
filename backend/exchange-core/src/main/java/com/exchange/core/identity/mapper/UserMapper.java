package com.exchange.core.identity.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.exchange.core.identity.domain.UserEntity;
import java.util.List;
import java.util.UUID;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper extends BaseMapper<UserEntity> {

    @Select("""
            SELECT r.code
            FROM roles r
            INNER JOIN user_roles ur ON ur.role_id = r.id
            WHERE ur.user_id = #{userId}
            """)
    List<String> findRoleCodesByUserId(@Param("userId") UUID userId);

    @Select("SELECT id FROM roles WHERE code = #{code}")
    Long findRoleIdByCode(@Param("code") String code);
}
