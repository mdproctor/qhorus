package io.casehub.platform.subscription;

import io.casehub.platform.api.expression.ExpressionEngineRegistry;
import io.casehub.platform.api.mcp.DefaultValue;
import io.casehub.platform.api.mcp.HttpMethod;
import io.casehub.platform.api.mcp.McpDomain;
import io.casehub.platform.api.mcp.PathParam;
import io.casehub.platform.api.mcp.PlatformMutation;
import io.casehub.platform.api.mcp.PlatformQuery;
import io.casehub.platform.api.mcp.RestMethod;
import io.casehub.platform.api.mcp.RestPath;
import io.casehub.platform.api.mcp.RestStatus;
import io.casehub.platform.api.expression.ExpressionEvaluator;
import io.casehub.platform.api.expression.JQExpressionEvaluator;
import io.casehub.platform.api.expression.MvelExpressionEvaluator;
import io.casehub.platform.api.identity.CurrentPrincipal;
import io.casehub.qhorus.api.subscription.NotificationTarget;
import io.casehub.qhorus.api.subscription.Subscription;
import io.casehub.qhorus.api.subscription.SubscriptionConstants;
import io.casehub.qhorus.api.subscription.SubscriptionInput;
import io.casehub.qhorus.api.subscription.SubscriptionPage;
import io.casehub.qhorus.api.subscription.SubscriptionQuery;
import io.casehub.qhorus.api.subscription.SubscriptionScope;
import io.casehub.qhorus.api.subscription.SubscriptionStore;
import io.casehub.qhorus.api.subscription.SubscriptionUpdate;
import io.casehub.qhorus.api.subscription.TargetType;

import java.util.List;
import java.util.Optional;

@McpDomain(value = "subscriptions", basePath = "/subscriptions")
public class SubscriptionService {

    private final SubscriptionStore        store;
    private final CurrentPrincipal         principal;
    private final ExpressionEngineRegistry expressionRegistry;

    public SubscriptionService(SubscriptionStore store,
                               CurrentPrincipal principal,
                               ExpressionEngineRegistry expressionRegistry) {
        this.store              = store;
        this.principal          = principal;
        this.expressionRegistry = expressionRegistry;
    }

    @PlatformMutation("Create a subscription")
    @RestPath("/")
    @RestStatus(201)
    public Subscription create(SubscriptionInput input) {
        var effectiveScope = input.scope();

        if (effectiveScope == SubscriptionScope.SYSTEM) {
            if (!principal.hasGroup(SubscriptionConstants.SYSTEM_SUBSCRIPTION_ADMIN_GROUP)) {
                throw new SecurityException("SYSTEM scope requires admin group membership");
            }
            validateSystemInvariants(input.targets(), input.filters());
        }

        final var targets = (effectiveScope != SubscriptionScope.SYSTEM
                             && (input.targets() == null || input.targets().isEmpty()))
                            ? List.of(new NotificationTarget(TargetType.USER, principal.actorId()))
                            : input.targets();

        final var securedInput = new SubscriptionInput(
                principal.actorId(),
                principal.tenancyId(),
                input.name(),
                input.eventType(),
                input.filters(),
                targets,
                input.includeActor(),
                input.template(),
                input.enabled(),
                effectiveScope
        );
        validateFilters(securedInput.filters());

        return store.store(securedInput);
    }

    @PlatformQuery("List subscriptions")
    @RestPath("/")
    public SubscriptionPage list(Boolean enabled, SubscriptionScope scope, String cursor, @DefaultValue("25") int limit) {
        return store.find(new SubscriptionQuery(
                scope == SubscriptionScope.SYSTEM ? null : principal.actorId(),
                principal.tenancyId(),
                scope,
                enabled,
                cursor,
                limit
        ));
    }

    @PlatformQuery("Get subscription by ID")
    @RestPath("/{id}")
    public Optional<Subscription> getById(@PathParam String id) {
        return store.findById(id, principal.actorId(), principal.tenancyId());
    }

    @PlatformMutation("Update a subscription")
    @RestMethod(HttpMethod.PATCH)
    @RestPath("/{id}")
    public Optional<Subscription> update(@PathParam String id, SubscriptionUpdate update) {
        var opt = store.findById(id, principal.actorId(), principal.tenancyId());
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        var existing = opt.get();
        checkSystemAccess(existing.scope());
        validateUpdate(existing, update);
        return store.update(id, principal.actorId(), principal.tenancyId(), update);
    }

    @PlatformMutation("Delete a subscription")
    @RestMethod(HttpMethod.DELETE)
    @RestPath("/{id}")
    public boolean delete(@PathParam String id) {
        var opt = store.findById(id, principal.actorId(), principal.tenancyId());
        if (opt.isEmpty()) {
            return false;
        }
        checkSystemAccess(opt.get().scope());
        return store.delete(id, principal.actorId(), principal.tenancyId());
    }

    @PlatformMutation("Enable a subscription")
    @RestMethod(HttpMethod.PATCH)
    @RestPath("/{id}/enable")
    public Optional<Subscription> enable(@PathParam String id) {
        var opt = store.findById(id, principal.actorId(), principal.tenancyId());
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        checkSystemAccess(opt.get().scope());
        return store.update(id, principal.actorId(), principal.tenancyId(),
                            new SubscriptionUpdate(null, null, null, null, null, null, true));
    }

    @PlatformMutation("Disable a subscription")
    @RestMethod(HttpMethod.PATCH)
    @RestPath("/{id}/disable")
    public Optional<Subscription> disable(@PathParam String id) {
        var opt = store.findById(id, principal.actorId(), principal.tenancyId());
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        checkSystemAccess(opt.get().scope());
        return store.update(id, principal.actorId(), principal.tenancyId(),
                            new SubscriptionUpdate(null, null, null, null, null, null, false));
    }

    /**
     * Applies the create-time invariants to the effective post-update subscription, so a
     * PATCH can never persist state that {@link #create(SubscriptionInput)} would reject.
     */
    private void validateUpdate(Subscription existing, SubscriptionUpdate update) {
        if (update == null) {
            return;
        }
        if (update.filters() != null) {
            validateFilters(update.filters());
        }
        if (existing.scope() == SubscriptionScope.SYSTEM) {
            var effectiveTargets = update.targets() != null ? update.targets() : existing.targets();
            var effectiveFilters = update.filters() != null ? update.filters() : existing.filters();
            validateSystemInvariants(effectiveTargets, effectiveFilters);
        }
    }

    private static void validateSystemInvariants(List<NotificationTarget> targets,
                                                 List<ExpressionEvaluator> filters) {
        if (targets == null || targets.isEmpty()) {
            throw new IllegalArgumentException("SYSTEM scope requires explicit targets");
        }
        if (filters == null) {
            return;
        }
        for (var filter : filters) {
            if (extractExpression(filter).contains("$me")) {
                throw new IllegalArgumentException("$me filter not allowed for SYSTEM scope");
            }
        }
    }

    private void validateFilters(List<ExpressionEvaluator> filters) {
        if (filters == null) {
            return;
        }
        for (var filter : filters) {
            try {
                expressionRegistry.validate(filter.type(), extractExpression(filter));
            } catch (Exception e) {
                throw new IllegalArgumentException("Invalid filter expression: " + e.getMessage(), e);
            }
        }
    }

    private void checkSystemAccess(SubscriptionScope scope) {
        if (scope == SubscriptionScope.SYSTEM
            && !principal.hasGroup(SubscriptionConstants.SYSTEM_SUBSCRIPTION_ADMIN_GROUP)) {
            throw new SecurityException("Unauthorized access to SYSTEM scope subscription");
        }
    }

    static String extractExpression(ExpressionEvaluator evaluator) {
        if (evaluator instanceof MvelExpressionEvaluator m) {return m.expression();}
        if (evaluator instanceof JQExpressionEvaluator j) {return j.expression();}
        throw new IllegalArgumentException("Unknown evaluator type: " + evaluator.type());
    }
}
