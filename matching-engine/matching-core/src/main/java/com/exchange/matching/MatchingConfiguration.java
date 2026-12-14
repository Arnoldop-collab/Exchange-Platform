package com.exchange.matching;

import com.exchange.matching.engine.MatchingEngine;
import com.exchange.matching.persistence.StpMode;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MatchingConfiguration {

    @Bean
    MatchingEngine matchingEngine(
            @Value("${matching.durable.enabled:true}") boolean durableEnabled,
            @Value("${matching.durable.data-dir:./data/matching}") String dataDir,
            @Value("${matching.durable.snapshot-every:10}") int snapshotEvery,
            @Value("${matching.stp-mode:EXPIRE_TAKER}") String stpMode) {
        StpMode mode = StpMode.valueOf(stpMode.toUpperCase());
        if (!durableEnabled) {
            return new MatchingEngine(null, mode, snapshotEvery);
        }
        return new MatchingEngine(Path.of(dataDir), mode, snapshotEvery);
    }
}
