package com.exchange.core.account.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.exchange.core.account.domain.AccountEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AccountMapper extends BaseMapper<AccountEntity> {
}
