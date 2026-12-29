package io.casehub.qhorus.subscription.spring.jpa;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.casehub.qhorus.api.notification.NotificationSeverity;
import io.casehub.qhorus.api.subscription.NotificationTarget;
import io.casehub.qhorus.api.subscription.NotificationTemplate;
import io.casehub.qhorus.api.subscription.Subscription;
import io.casehub.qhorus.api.subscription.SubscriptionInput;
import io.casehub.qhorus.api.subscription.SubscriptionPage;
import io.casehub.qhorus.api.subscription.SubscriptionQuery;
import io.casehub.qhorus.api.subscription.SubscriptionScope;
import io.casehub.qhorus.api.subscription.SubscriptionUpdate;
import io.casehub.qhorus.api.subscription.TargetType;
import io.casehub.qhorus.subscription.jpa.SubscriptionEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(SpringSubscriptionStoreTest.TestConfig.class)
class SpringSubscriptionStoreTest {

    private static final String OWNER = "user-1";
    private static final String TENANT = "test-tenant";

    @Configuration
    @AutoConfigurationPackage
    @EnableJpaRepositories(basePackageClasses = SubscriptionEntityRepository.class)
    @EntityScan(basePackageClasses = SubscriptionEntity.class)
    static class TestConfig {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper().findAndRegisterModules();
        }

        @Bean
        SpringSubscriptionStore springSubscriptionStore(
                SubscriptionEntityRepository repo,
                ObjectMapper mapper,
                ApplicationEventPublisher events) {
            return new SpringSubscriptionStore(repo, mapper, events);
        }
    }

    @Autowired SpringSubscriptionStore store;
    @Autowired jakarta.persistence.EntityManager em;

    private SubscriptionInput testInput(String name) {
        return new SubscriptionInput(
                OWNER, TENANT, name, "test.event",
                List.of(),
                List.of(new NotificationTarget(TargetType.USER, OWNER)),
                false,
                new NotificationTemplate("{title}", null, NotificationSeverity.INFO,
                        "test", null, "case", "entityId", "actorId", null),
                true,
                SubscriptionScope.USER);
    }

    @Test
    void storeAndFindById() {
        Subscription sub = store.store(testInput("Sub 1"));
        assertNotNull(sub.id());
        assertEquals("Sub 1", sub.name());

        em.clear();
        Optional<Subscription> found = store.findById(sub.id(), OWNER, TENANT);
        assertTrue(found.isPresent());
        assertEquals("Sub 1", found.get().name());
        assertEquals(sub.createdAt(), found.get().createdAt());
    }

    @Test
    void findReturnsPage() {
        store.store(testInput("Sub 1"));
        store.store(testInput("Sub 2"));

        SubscriptionPage page = store.find(new SubscriptionQuery(OWNER, TENANT, SubscriptionScope.USER, null, null, 10));
        assertEquals(2, page.subscriptions().size());
    }

    @Test
    void update() {
        Subscription sub = store.store(testInput("Original"));
        Optional<Subscription> updated = store.update(sub.id(), OWNER, TENANT,
                new SubscriptionUpdate("Updated", null, null, null, null, null, null));

        assertTrue(updated.isPresent());
        assertEquals("Updated", updated.get().name());
    }

    @Test
    void delete() {
        Subscription sub = store.store(testInput("To Delete"));
        assertTrue(store.delete(sub.id(), OWNER, TENANT));
        assertTrue(store.findById(sub.id(), OWNER, TENANT).isEmpty());
    }

    @Test
    void deleteNonExistentReturnsFalse() {
        assertFalse(store.delete("nonexistent", OWNER, TENANT));
    }

    @Test
    void findAllEnabled() {
        store.store(testInput("Enabled"));
        store.store(new SubscriptionInput(
                OWNER, TENANT, "Disabled", "test.event",
                List.of(),
                List.of(new NotificationTarget(TargetType.USER, OWNER)),
                false,
                new NotificationTemplate("{title}", null, NotificationSeverity.INFO,
                        "test", null, "case", "entityId", "actorId", null),
                false, SubscriptionScope.USER));

        List<Subscription> enabled = store.findAllEnabled().toList();
        assertEquals(1, enabled.size());
        assertEquals("Enabled", enabled.getFirst().name());
    }

    @Test
    void cursorPaginationUsesPersistedPrecisionWithManagedEntities() {
        var base = java.time.Instant.parse("2026-11-09T10:00:00.123456123Z");
        for (int i = 0; i < 5; i++) {
            var entity = SubscriptionEntity.fromInput(testInput("Nano " + i), new ObjectMapper());
            entity.createdAt = base.plusSeconds(i);
            em.persist(entity);
        }
        em.flush();

        var first = store.find(new SubscriptionQuery(OWNER, TENANT, SubscriptionScope.USER, null, null, 3));
        assertEquals(3, first.subscriptions().size());
        assertNotNull(first.nextCursor());
        var second = store.find(new SubscriptionQuery(OWNER, TENANT, SubscriptionScope.USER, null, first.nextCursor(), 3));
        assertEquals(2, second.subscriptions().size());
        assertNull(second.nextCursor());
        var ids = java.util.stream.Stream.concat(first.subscriptions().stream(), second.subscriptions().stream())
                .map(Subscription::id).collect(java.util.stream.Collectors.toSet());
        assertEquals(5, ids.size());
    }

    @Test
    void cursorPagination() {
        for (int i = 0; i < 5; i++) {
            store.store(testInput("Sub " + i));
        }

        SubscriptionPage page1 = store.find(new SubscriptionQuery(OWNER, TENANT, SubscriptionScope.USER, null, null, 3));
        assertEquals(3, page1.subscriptions().size());
        assertNotNull(page1.nextCursor());

        SubscriptionPage page2 = store.find(new SubscriptionQuery(OWNER, TENANT, SubscriptionScope.USER, null, page1.nextCursor(), 3));
        assertEquals(2, page2.subscriptions().size());
        assertNull(page2.nextCursor());
    }

    @Test
    void cursorPreservesSubMillisecondPrecision() {
        Subscription newer = store.store(testInput("Newer"));
        Subscription older = store.store(testInput("Older"));
        setCreatedAt(newer.id(), java.time.Instant.parse("2026-11-09T10:00:00.123900Z"));
        setCreatedAt(older.id(), java.time.Instant.parse("2026-11-09T10:00:00.123800Z"));

        SubscriptionPage page1 = store.find(new SubscriptionQuery(OWNER, TENANT, SubscriptionScope.USER, null, null, 1));
        assertEquals(List.of(newer.id()), page1.subscriptions().stream().map(Subscription::id).toList());
        assertNotNull(page1.nextCursor());

        SubscriptionPage page2 = store.find(new SubscriptionQuery(OWNER, TENANT, SubscriptionScope.USER, null, page1.nextCursor(), 1));
        assertEquals(List.of(older.id()), page2.subscriptions().stream().map(Subscription::id).toList());
    }

    private void setCreatedAt(String id, java.time.Instant createdAt) {
        em.flush();
        em.createQuery("UPDATE SubscriptionEntity SET createdAt = :createdAt WHERE id = :id")
          .setParameter("createdAt", createdAt)
          .setParameter("id", id)
          .executeUpdate();
        em.clear();
    }
}
