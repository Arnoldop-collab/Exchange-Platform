package com.exchange.core.market;

import com.exchange.core.userdata.UserDataWsHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class MarketWsConfig implements WebSocketConfigurer {

    private final MarketWsHandler marketHandler;
    private final UserDataWsHandler userDataHandler;

    public MarketWsConfig(MarketWsHandler marketHandler, UserDataWsHandler userDataHandler) {
        this.marketHandler = marketHandler;
        this.userDataHandler = userDataHandler;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(marketHandler, "/ws/v1/market").setAllowedOrigins("*");
        registry.addHandler(userDataHandler, "/ws/v1/userData").setAllowedOrigins("*");
    }
}
