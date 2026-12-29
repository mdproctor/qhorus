package io.casehub.qhorus.subscription.inmem.quarkus;

import io.casehub.qhorus.api.subscription.SubscriptionCreated;
import io.casehub.qhorus.api.subscription.SubscriptionDeleted;
import io.casehub.qhorus.api.subscription.SubscriptionUpdated;
import io.casehub.qhorus.subscription.inmem.InMemorySubscriptionStore;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.enterprise.inject.Alternative;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;

@ApplicationScoped
public class SubscriptionsInmemBeans {

    @Inject Event<SubscriptionCreated> createdEvent;
    @Inject Event<SubscriptionUpdated> updatedEvent;
    @Inject Event<SubscriptionDeleted> deletedEvent;

    @Produces
    @Alternative
    @Priority(100)
    @ApplicationScoped
    public InMemorySubscriptionStore inMemorySubscriptionStore() {
        return new InMemorySubscriptionStore(
                e -> createdEvent.fireAsync(e),
                e -> updatedEvent.fireAsync(e),
                e -> deletedEvent.fireAsync(e));
    }
}
