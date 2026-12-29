package io.casehub.qhorus.notification.rest;

import io.casehub.platform.api.identity.CurrentPrincipal;
import io.casehub.qhorus.api.notification.settings.NotificationPreferenceApi;
import io.casehub.qhorus.api.notification.settings.NotificationPreferenceStore;
import io.casehub.qhorus.api.notification.settings.NotificationPreferenceUpdate;
import io.casehub.qhorus.api.notification.settings.NotificationPreferences;
import io.casehub.qhorus.notification.PreferenceValidator;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.BadRequestException;

import java.time.Instant;
import java.util.Map;

@ApplicationScoped
public class NotificationPreferenceService implements NotificationPreferenceApi {

    private final NotificationPreferenceStore store;
    private final CurrentPrincipal principal;
    private final PreferenceValidator validator;

    @Inject
    public NotificationPreferenceService(NotificationPreferenceStore store,
                                          CurrentPrincipal principal,
                                          PreferenceValidator validator) {
        this.store = store;
        this.principal = principal;
        this.validator = validator;
    }

    @Override
    public NotificationPreferences get() {
        return store.get(principal.actorId(), principal.tenancyId())
                    .orElseGet(() -> new NotificationPreferences(
                            principal.actorId(),
                            principal.tenancyId(),
                            Map.of(),
                            null,
                            Instant.EPOCH
                    ));
    }

    @Override
    public NotificationPreferences update(NotificationPreferenceUpdate update) {
        var existing = store.get(principal.actorId(), principal.tenancyId()).orElse(null);
        try {
            validator.validate(update, existing);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(e.getMessage());
        }
        return store.update(principal.actorId(), principal.tenancyId(), update);
    }
}
