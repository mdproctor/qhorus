package io.casehub.qhorus.delivery;

import io.casehub.qhorus.api.delivery.DeliveryChannelDescriptor;
import io.casehub.qhorus.api.delivery.DeliveryChannelRegistry;
import io.casehub.qhorus.api.delivery.NotificationDeliverer;

import java.util.Optional;
import java.util.Set;

public class NoOpDeliveryChannelRegistry implements DeliveryChannelRegistry {
    @Override public void register(final DeliveryChannelDescriptor descriptor, final NotificationDeliverer deliverer) {}
    @Override public Optional<DeliveryChannelDescriptor> resolve(final String channelId) { return Optional.empty(); }
    @Override public Optional<NotificationDeliverer> resolveDeliverer(final String channelId) { return Optional.empty(); }
    @Override public Set<DeliveryChannelDescriptor> discover() { return Set.of(); }
}
