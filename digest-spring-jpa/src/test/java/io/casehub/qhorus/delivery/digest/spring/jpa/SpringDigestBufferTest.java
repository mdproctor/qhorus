package io.casehub.qhorus.delivery.digest.spring.jpa;

import io.casehub.qhorus.api.delivery.DigestBufferKey;
import io.casehub.qhorus.api.notification.NotificationInput;
import io.casehub.qhorus.api.notification.NotificationSeverity;
import io.casehub.qhorus.api.notification.NotificationSource;
import io.casehub.qhorus.delivery.digest.jpa.DigestBufferEntity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import(SpringDigestBufferTest.TestConfig.class)
class SpringDigestBufferTest {

    private static final String TENANT = "test-tenant";
    private static final DigestBufferKey KEY = new DigestBufferKey("user-1", TENANT, "email");

    @Configuration
    @AutoConfigurationPackage
    @EnableJpaRepositories(basePackageClasses = DigestBufferEntityRepository.class)
    @EntityScan(basePackageClasses = DigestBufferEntity.class)
    static class TestConfig {
        @Bean
        SpringDigestBuffer springDigestBuffer(DigestBufferEntityRepository repo) {
            return new SpringDigestBuffer(repo, 0);
        }
    }

    @Autowired SpringDigestBuffer buffer;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired DigestBufferEntityRepository repo;

    private NotificationInput testNotification(String title) {
        return new NotificationInput(
                "user-1", TENANT, title, null, "test.event",
                NotificationSeverity.INFO, null,
                new NotificationSource("evt-1", "case", "case-1", "actor-1"), null);
    }

    @Test
    void addAndDrain() {
        buffer.add(KEY, testNotification("Alert 1"));
        buffer.add(KEY, testNotification("Alert 2"));

        List<NotificationInput> drained = buffer.drain(KEY);
        assertEquals(2, drained.size());
        assertEquals("Alert 1", drained.get(0).title());
        assertEquals("Alert 2", drained.get(1).title());

        assertTrue(buffer.drain(KEY).isEmpty());
    }

    @Test
    void pendingKeys() {
        buffer.add(KEY, testNotification("A"));
        buffer.add(new DigestBufferKey("user-2", TENANT, "sms"), testNotification("B"));

        Set<DigestBufferKey> keys = buffer.pendingKeys();
        assertEquals(2, keys.size());
        assertTrue(keys.contains(KEY));
    }

    @Test
    void pendingCount() {
        buffer.add(KEY, testNotification("A"));
        buffer.add(KEY, testNotification("B"));

        assertEquals(2, buffer.pendingCount(KEY));
    }

    @Test
    void oldestPendingTimestamp() {
        buffer.add(KEY, testNotification("A"));

        assertTrue(buffer.oldestPendingTimestamp(KEY).isPresent());
        assertTrue(buffer.oldestPendingTimestamp(
                new DigestBufferKey("nobody", TENANT, "email")).isEmpty());
    }

    @Test
    void pendingKeysForUser() {
        buffer.add(KEY, testNotification("A"));
        buffer.add(new DigestBufferKey("user-1", TENANT, "sms"), testNotification("B"));
        buffer.add(new DigestBufferKey("user-2", TENANT, "email"), testNotification("C"));

        Set<DigestBufferKey> keys = buffer.pendingKeysForUser("user-1", TENANT);
        assertEquals(2, keys.size());
    }

    @Test
    void drainReturnsChronologicalOrder() {
        buffer.add(KEY, testNotification("First"));
        buffer.add(KEY, testNotification("Second"));
        buffer.add(KEY, testNotification("Third"));

        List<NotificationInput> drained = buffer.drain(KEY);
        assertEquals(3, drained.size());
        assertEquals("First", drained.get(0).title());
        assertEquals("Third", drained.get(2).title());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void failedHandoffKeepsBufferedNotifications() {
        buffer.add(KEY, testNotification("Keep me"));
        try {
            assertThrows(IllegalStateException.class, () -> buffer.drain(KEY, items -> {
                throw new IllegalStateException("Tracking unavailable");
            }));
            assertEquals(1, buffer.pendingCount(KEY));
        } finally {
            repo.deleteAll();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDrainSkipsRowsClaimedByAnotherTransaction() throws Exception {
        buffer.add(KEY, testNotification("Only once"));
        var drained = new CountDownLatch(1);
        var commit = new CountDownLatch(1);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            var first = executor.submit(() -> new TransactionTemplate(transactionManager).execute(status -> {
                var items = buffer.drain(KEY);
                drained.countDown();
                try {
                    if (!commit.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Commit not released");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                return items;
            }));
            try {
                assertTrue(drained.await(10, TimeUnit.SECONDS));
                var second = executor.submit(() -> buffer.drain(KEY));
                assertTrue(second.get(5, TimeUnit.SECONDS).isEmpty());
            } finally {
                commit.countDown();
            }
            assertEquals(1, first.get(10, TimeUnit.SECONDS).size());
        } finally {
            repo.deleteAll();
        }
        assertEquals(0, buffer.pendingCount(KEY));
    }
}
