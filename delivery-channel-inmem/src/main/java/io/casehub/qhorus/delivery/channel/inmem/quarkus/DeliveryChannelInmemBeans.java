package io.casehub.qhorus.delivery.channel.inmem.quarkus;

import io.casehub.qhorus.delivery.channel.inmem.InMemoryDeliveryChannelRegistry;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

@ApplicationScoped
public class DeliveryChannelInmemBeans {

    @Produces
    @ApplicationScoped
    public InMemoryDeliveryChannelRegistry inMemoryDeliveryChannelRegistry() {
        return new InMemoryDeliveryChannelRegistry();
    }
}
