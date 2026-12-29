package io.casehub.qhorus.notification.rest;

import io.casehub.qhorus.api.notification.NotificationInput;
import io.casehub.qhorus.api.notification.ReplyHint;
import io.casehub.qhorus.api.notification.ReplyHintResolver;
import io.casehub.qhorus.api.subscription.EntityWatcherProvider;
import io.quarkus.arc.DefaultBean;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import java.util.Set;

@ApplicationScoped
class TestNoOpBeans {

    @Produces
    @DefaultBean
    ReplyHintResolver replyHintResolver() {
        return NotificationInput::replyHint;
    }

    @Produces
    @DefaultBean
    EntityWatcherProvider entityWatcherProvider() {
        return (entityType, entityId, tenancyId) -> Set.of();
    }
}
