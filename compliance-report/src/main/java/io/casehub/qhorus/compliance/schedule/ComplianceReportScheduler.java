package io.casehub.qhorus.compliance.schedule;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.casehub.qhorus.api.delivery.DigestSchedule;
import io.casehub.qhorus.compliance.core.format.ReportRenderingService;
import io.casehub.qhorus.compliance.core.report.JudgmentFulfillmentReportService;
import io.casehub.qhorus.compliance.core.report.ObligationReportService;
import io.casehub.qhorus.compliance.core.report.ViolationReportService;
import io.casehub.qhorus.compliance.core.signing.ComplianceReportSigningService;
import io.casehub.qhorus.compliance.core.signing.SigningResult;
import io.casehub.qhorus.compliance.core.schedule.ComplianceReportGeneratedEvent;
import io.casehub.qhorus.compliance.core.schedule.ComplianceReportSchedule;
import io.casehub.qhorus.compliance.core.storage.ComplianceReportRecord;
import io.casehub.qhorus.compliance.core.storage.ComplianceReportStorageService;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.Map;

@ApplicationScoped
public class ComplianceReportScheduler {

    private static final Logger LOG = Logger.getLogger(ComplianceReportScheduler.class);

    @Inject ComplianceReportScheduleStore scheduleStore;
    @Inject ComplianceReportStorageService storageService;
    @Inject ObligationReportService obligationService;
    @Inject ViolationReportService violationService;
    @Inject JudgmentFulfillmentReportService judgmentFulfillmentService;
    @Inject io.casehub.qhorus.compliance.core.verification.PropertyVerificationService propertyVerificationService;
    @Inject ReportRenderingService renderingService;
    @Inject ComplianceReportSigningService signingService;

    @Inject Event<ComplianceReportGeneratedEvent> generatedEvent;
    @Inject ObjectMapper objectMapper;
    @Inject
    @org.eclipse.microprofile.config.inject.ConfigProperty(name = "casehub.qhorus.compliance.retention-days")
    java.util.Optional<Integer> retentionDays;


    @Scheduled(every = "1h")
    void sweep() {
        Instant now = Instant.now();
        for (ComplianceReportSchedule schedule : scheduleStore.findEnabled()) {
            try {
                DigestSchedule timing = objectMapper.readValue(schedule.scheduleJson, DigestSchedule.class);
                Instant lastRun = schedule.lastRunAt != null ? schedule.lastRunAt : Instant.EPOCH;
                if (timing.isFlushDue(lastRun, lastRun, now)) {
                    generateAndStore(schedule, lastRun, now);
                    scheduleStore.updateLastRunAt(schedule.id, now);
                }
            } catch (Exception e) {
                LOG.warnf("Compliance report generation failed for schedule %s: %s",
                        schedule.id, e.getMessage());
            }
        }
    }

    @Scheduled(every = "6h", identity = "compliance-retention-purge")
    void purgeExpired() {
        if (retentionDays.isEmpty()) {
            return;
        }
        Instant cutoff = Instant.now().minus(java.time.Duration.ofDays(retentionDays.get()));
        java.util.List<ComplianceReportRecord> expired =
                storageService.findOlderThan(cutoff);
        int purged = 0;
        for (var record : expired) {
            try {
                LOG.infof("Purging compliance report %s (type=%s, tenant=%s, generated=%s)",
                          record.id, record.reportType, record.tenancyId, record.generatedAt);
                storageService.delete(record.id);
                purged++;
            } catch (Exception e) {
                LOG.warnf(e, "Failed to purge compliance report %s", record.id);
            }
        }
        if (purged > 0) {
            LOG.infof("Compliance retention purge complete: %d reports purged (cutoff=%s)", purged, cutoff);
        }
    }


    private void generateAndStore(ComplianceReportSchedule schedule, Instant from, Instant now) {
        Object report = switch (schedule.reportType) {
            case OBLIGATION -> obligationService.generate(
                    schedule.channelId, from, now, null, schedule.tenancyId);
            case VIOLATION -> {
                if (schedule.channelId == null) {
                    throw new IllegalStateException("VIOLATION schedule requires channelId");
                }
                yield violationService.generate(schedule.channelId, from, now, schedule.tenancyId);
            }
            case JUDGMENT_FULFILLMENT -> judgmentFulfillmentService.generate(
                    from, now, null, null, schedule.tenancyId);
            case PROPERTY_VERIFICATION -> propertyVerificationService.verify(
                    schedule.tenancyId, from, now);
            default -> throw new IllegalStateException(
                    "Scheduled generation not supported for " + schedule.reportType);
        };

        byte[] rendered = renderingService.render(report, schedule.format);
        SigningResult signingResult = signingService.sign(rendered, schedule.format, schedule.tenancyId);

        ComplianceReportRecord record = storageService.storeWithSignature(
                schedule.reportType, rendered, schedule.format, schedule.id,
                schedule.tenancyId, signingResult);

        generatedEvent.fireAsync(new ComplianceReportGeneratedEvent(
                record.id, schedule.reportType, schedule.tenancyId,
                record.artefactId, now, schedule.id,
                "system:compliance-scheduler", Map.of(),
                record.signatureStatus, record.signatureArtefactId));
    }
}
