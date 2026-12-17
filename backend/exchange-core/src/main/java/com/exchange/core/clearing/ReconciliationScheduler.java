package com.exchange.core.clearing;

import com.exchange.core.clearing.ReconciliationService.Report;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodic financial reconciliation (LOCAL/prod-ready gate). Read-only checks; alerts via audit + log.
 */
@Component
@ConditionalOnProperty(name = "exchange.reconciliation.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class ReconciliationScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationScheduler.class);

    private final ReconciliationService reconciliationService;
    private final JdbcTemplate jdbc;

    @Value("${exchange.reconciliation.alert-on-gap:true}")
    private boolean alertOnGap;

    public ReconciliationScheduler(ReconciliationService reconciliationService, JdbcTemplate jdbc) {
        this.reconciliationService = reconciliationService;
        this.jdbc = jdbc;
    }

    @Scheduled(fixedDelayString = "${exchange.reconciliation.poll-ms:60000}", initialDelayString = "15000")
    public void tick() {
        Report report = reconciliationService.runAndPersist("SCHEDULER");
        if (!report.balanced() && alertOnGap) {
            log.error(
                    "RECONCILIATION_GAP findingCount={} balanced={}",
                    report.findingCount(),
                    report.balanced());
            jdbc.update(
                    """
                    INSERT INTO audit_logs(actor_id, action, resource, result, detail)
                    VALUES (NULL, 'RECONCILE_SCHEDULER', 'reconciliation', 'GAP', ?)
                    """,
                    "findingCount=" + report.findingCount());
        } else {
            log.info("reconciliation ok findingCount={}", report.findingCount());
        }
    }
}
