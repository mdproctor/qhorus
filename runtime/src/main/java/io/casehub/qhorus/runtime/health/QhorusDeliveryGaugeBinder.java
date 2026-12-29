package io.casehub.qhorus.runtime.health;

import io.casehub.qhorus.api.delivery.DeliveryChannelRegistry;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

@ApplicationScoped
public class QhorusDeliveryGaugeBinder implements MeterBinder {

    @Inject
    Instance<DeliveryChannelRegistry> channelRegistry;

    @Override
    public void bindTo(MeterRegistry registry) {
        if (!channelRegistry.isUnsatisfied()) {
            Gauge.builder("casehub.qhorus.delivery.channels.registered",
                          channelRegistry.get(), r -> r.discover().size())
                 .register(registry);
        }
    }
}
