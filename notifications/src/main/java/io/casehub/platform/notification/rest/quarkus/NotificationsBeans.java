package io.casehub.qhorus.notification.rest.quarkus;

import io.casehub.qhorus.api.delivery.DeliveryChannelRegistry;
import io.casehub.qhorus.notification.PreferenceValidator;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

@ApplicationScoped
public class NotificationsBeans {

    @Produces
    @ApplicationScoped
    public PreferenceValidator preferenceValidator(DeliveryChannelRegistry channelRegistry) {
        return new PreferenceValidator(channelRegistry);
    }
}
