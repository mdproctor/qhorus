package io.casehub.qhorus.runtime;

import io.casehub.platform.api.datasource.DataSource;
import io.casehub.platform.api.datasource.DataSourceRegistry;
import io.casehub.platform.api.subscription.SubscribableEvent;
import io.casehub.qhorus.api.message.CommitmentDeclinedEvent;
import io.casehub.qhorus.api.message.CommitmentExpiredEvent;
import io.casehub.qhorus.api.subscription.SubscriptionStore;
import io.casehub.qhorus.api.store.ChannelMembershipStore;
import io.casehub.qhorus.api.store.CommitmentStore;
import io.casehub.qhorus.notification.dispatch.CommitmentLifecycleNotifier;
import io.casehub.qhorus.notification.dispatch.ObligationNotificationObserver;
import io.casehub.qhorus.runtime.gateway.BroadcastNotificationBackend;
import io.casehub.qhorus.subscription.ObligationSubscriptionSeeder;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.inject.Produces;
import org.jboss.logging.Logger;

import java.util.Optional;
import java.util.function.Consumer;

import static io.casehub.platform.api.identity.TenancyConstants.PLATFORM_TENANT_ID;
import static io.casehub.qhorus.api.subscription.SubscriptionConstants.NOTIFICATION_DATASOURCE_PATH;

@ApplicationScoped
public class NotificationWiring {

    private static final Logger LOG = Logger.getLogger(NotificationWiring.class);

    @Produces
    @ApplicationScoped
    public ObligationNotificationObserver obligationNotificationObserver(
            CommitmentStore commitmentStore,
            DataSourceRegistry dataSourceRegistry) {
        return new ObligationNotificationObserver(commitmentStore, eventSink(dataSourceRegistry));
    }

    @Produces
    @ApplicationScoped
    CommitmentLifecycleNotifier commitmentLifecycleNotifier(
            CommitmentStore commitmentStore,
            DataSourceRegistry dataSourceRegistry) {
        return new CommitmentLifecycleNotifier(commitmentStore, eventSink(dataSourceRegistry));
    }

    @Produces
    @ApplicationScoped
    public BroadcastNotificationBackend broadcastNotificationBackend(
            ChannelMembershipStore membershipStore,
            DataSourceRegistry dataSourceRegistry) {
        return new BroadcastNotificationBackend(membershipStore, eventSink(dataSourceRegistry));
    }

    void onStartup(@Observes StartupEvent event, SubscriptionStore subscriptionStore) {
        new ObligationSubscriptionSeeder(subscriptionStore).seed();
    }

    void onDeclined(@ObservesAsync CommitmentDeclinedEvent event,
                    CommitmentLifecycleNotifier notifier) {
        notifier.onDeclined(event);
    }

    void onExpired(@ObservesAsync CommitmentExpiredEvent event,
                   CommitmentLifecycleNotifier notifier) {
        notifier.onExpired(event);
    }

    private Consumer<SubscribableEvent> eventSink(DataSourceRegistry registry) {
        return event -> {
            try {
                Optional<DataSource<?>> ds = registry.resolveSource(
                        NOTIFICATION_DATASOURCE_PATH, PLATFORM_TENANT_ID);
                if (ds.isEmpty()) {
                    LOG.warnf("Notification DataSource not available — dropping event");
                    return;
                }
                @SuppressWarnings("unchecked")
                DataSource<Object> source = (DataSource<Object>) ds.get();
                source.add(event);
            } catch (Exception e) {
                LOG.warnf("Failed to fire notification event: %s", e.getMessage());
            }
        };
    }
}
