package com.exchange.matching;

import com.exchange.matching.engine.MatchingEngine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MatchingConfiguration {

    @Bean
    MatchingEngine matchingEngine() {
        return new MatchingEngine();
    }
}
