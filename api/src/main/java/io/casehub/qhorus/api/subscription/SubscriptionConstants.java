package io.casehub.qhorus.api.subscription;

import io.casehub.platform.api.path.Path;

/**
 * Constants for subscription SPI and notification routing.
 */
public final class SubscriptionConstants {

    /**
     * DataSource path for notification events. Subscription matcher publishes generated
     * notifications to this DataSource path for downstream consumption by NotificationStore.
     */
    public static final Path NOTIFICATION_DATASOURCE_PATH =
            Path.of("casehub", "platform", "notifications");
    public static final String SYSTEM_SUBSCRIPTION_ADMIN_GROUP = "subscription-admins";


    private SubscriptionConstants() {
        // Utility class — no instances
    }
}
