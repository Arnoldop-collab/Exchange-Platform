package com.exchange.core.common.config;

import com.baomidou.mybatisplus.autoconfigure.ConfigurationCustomizer;
import com.exchange.core.common.mybatis.UuidTypeHandler;
import java.util.UUID;
import org.apache.ibatis.type.JdbcType;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@MapperScan({
    "com.exchange.core.identity.mapper",
    "com.exchange.core.account.mapper"
})
public class MybatisPlusConfig {

    @Bean
    ConfigurationCustomizer uuidTypeHandlerCustomizer() {
        return configuration ->
                configuration.getTypeHandlerRegistry().register(UUID.class, JdbcType.OTHER, new UuidTypeHandler());
    }
}
