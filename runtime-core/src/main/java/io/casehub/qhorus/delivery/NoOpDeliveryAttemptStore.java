package io.casehub.qhorus.delivery;

import io.casehub.qhorus.api.delivery.DeliveryAttempt;
import io.casehub.qhorus.api.delivery.DeliveryAttemptPage;
import io.casehub.qhorus.api.delivery.DeliveryAttemptQuery;
import io.casehub.qhorus.api.delivery.DeliveryAttemptStore;
import io.casehub.qhorus.api.delivery.DeliverySourceType;
import io.casehub.qhorus.api.delivery.EngagementEvent;

import java.time.Instant;
import java.util.List;

public class NoOpDeliveryAttemptStore implements DeliveryAttemptStore {
    @Override public void store(DeliveryAttempt attempt) {}
    @Override public void update(DeliveryAttempt attempt) {}
    @Override public DeliveryAttempt findById(String id) { return null; }
    @Override public DeliveryAttempt findById(String id, String tenancyId) { return null; }
    @Override public List<DeliveryAttempt> claimRetryable(Instant now, int batchSize) { return List.of(); }
    @Override public DeliveryAttemptPage find(DeliveryAttemptQuery query) { return new DeliveryAttemptPage(List.of(), null); }
    @Override public List<DeliveryAttempt> findBySource(String sourceId, DeliverySourceType sourceType, String tenancyId) { return List.of(); }
    @Override public void recordEngagement(EngagementEvent event) {}
    @Override public List<EngagementEvent> findEngagementsByAttemptId(String attemptId, String tenancyId) { return List.of(); }
    @Override public List<EngagementEvent> findEngagementsBySource(String sourceId, DeliverySourceType sourceType, String tenancyId) { return List.of(); }
}
