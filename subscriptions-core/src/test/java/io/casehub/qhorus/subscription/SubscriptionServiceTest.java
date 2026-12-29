package io.casehub.platform.subscription;

import io.casehub.platform.api.expression.ExpressionEngineRegistry;
import io.casehub.platform.api.expression.MvelExpressionEvaluator;
import io.casehub.platform.api.identity.CurrentPrincipal;
import io.casehub.qhorus.api.notification.NotificationSeverity;
import io.casehub.qhorus.api.subscription.NotificationTarget;
import io.casehub.qhorus.api.subscription.NotificationTemplate;
import io.casehub.qhorus.api.subscription.Subscription;
import io.casehub.qhorus.api.subscription.SubscriptionConstants;
import io.casehub.qhorus.api.subscription.SubscriptionInput;
import io.casehub.qhorus.api.subscription.SubscriptionPage;
import io.casehub.qhorus.api.subscription.SubscriptionQuery;
import io.casehub.qhorus.api.subscription.SubscriptionScope;
import io.casehub.qhorus.api.subscription.SubscriptionStore;
import io.casehub.qhorus.api.subscription.SubscriptionUpdate;
import io.casehub.qhorus.api.subscription.TargetType;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SubscriptionServiceTest {
    @Test
    void classCarriesMcpDomainAnnotation() {
        var ann = SubscriptionService.class.getAnnotation(
                io.casehub.platform.api.mcp.McpDomain.class);
        assertThat(ann).isNotNull();
        assertThat(ann.value()).isEqualTo("subscriptions");
        assertThat(ann.basePath()).isEqualTo("/subscriptions");
    }

    @Test
    void methodsCarryOperationAnnotations() {
        long annotatedCount = java.util.Arrays.stream(SubscriptionService.class.getDeclaredMethods())
                                              .filter(m -> m.isAnnotationPresent(io.casehub.platform.api.mcp.PlatformQuery.class)
                                                           || m.isAnnotationPresent(io.casehub.platform.api.mcp.PlatformMutation.class))
                                              .count();
        assertThat(annotatedCount).isGreaterThanOrEqualTo(7);
    }


    private static final NotificationTemplate TEMPLATE = new NotificationTemplate(
            "title", "body", NotificationSeverity.INFO, "cat", null, "entity", "entityId", "actorId", null);

    private final StubStore store = new StubStore();

    private final CurrentPrincipal principal = new CurrentPrincipal() {
        @Override public String actorId() { return "user-1"; }
        @Override public String tenancyId() { return "tenant-1"; }
        @Override public boolean hasGroup(String group) {
            return SubscriptionConstants.SYSTEM_SUBSCRIPTION_ADMIN_GROUP.equals(group);
        }
        @Override public Set<String> groups() { return Set.of(SubscriptionConstants.SYSTEM_SUBSCRIPTION_ADMIN_GROUP); }
        @Override public boolean isCrossTenantAdmin() { return false; }
    };

    private final CurrentPrincipal nonAdminPrincipal = new CurrentPrincipal() {
        @Override public String actorId() { return "user-2"; }
        @Override public String tenancyId() { return "tenant-1"; }
        @Override public boolean hasGroup(String group) { return false; }
        @Override public Set<String> groups() { return Set.of(); }
        @Override public boolean isCrossTenantAdmin() { return false; }
    };

    private final ExpressionEngineRegistry expressionRegistry = new ExpressionEngineRegistry() {
        @Override public void register(io.casehub.platform.api.expression.ExpressionEngine engine) {}
        @Override public java.util.Optional<io.casehub.platform.api.expression.ExpressionEngine> resolve(String type) { return java.util.Optional.empty(); }
        @Override public void validate(String type, String expression) {
            if (expression.startsWith("(") && !expression.contains(")")) {
                throw new IllegalArgumentException("unbalanced parenthesis");
            }
        }
        @Override public <C, R> io.casehub.platform.api.expression.CompiledExpression<C, R> compile(String type, String expression, Class<C> ct, Class<R> rt) { return null; }
        @Override public <C, R> io.casehub.platform.api.expression.CompiledExpression<C, R> compile(String type, String expression, Class<C> ct, Class<R> rt, java.util.Map<String, Object> variables) { return null; }
    };

    @Test
    void create_system_scope_without_admin_throws() {
        var service = new SubscriptionService(store, nonAdminPrincipal, expressionRegistry);
        var input = new SubscriptionInput("caller", "t1", "test", "test.event",
                List.of(), List.of(new NotificationTarget(TargetType.USER, "x")),
                false, TEMPLATE, true, SubscriptionScope.SYSTEM);

        assertThatThrownBy(() -> service.create(input))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void create_user_scope_auto_adds_principal_target() {
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var input = new SubscriptionInput("caller", "t1", "test", "test.event",
                List.of(), List.of(), false, TEMPLATE, true, SubscriptionScope.USER);

        var result = service.create(input);
        assertThat(result).isNotNull();
        assertThat(store.lastInput.targets()).hasSize(1);
        assertThat(store.lastInput.targets().get(0).id()).isEqualTo("user-1");
    }

    @Test
    void list_delegates_to_store() {
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var result = service.list(null, null, null, 25);
        assertThat(result).isNotNull();
    }

    @Test
    void getById_returns_optional() {
        var service = new SubscriptionService(store, principal, expressionRegistry);
        assertThat(service.getById("missing")).isEmpty();
    }

    @Test
    void delete_system_scope_non_admin_throws() {
        store.systemSubscription = true;
        var service = new SubscriptionService(store, nonAdminPrincipal, expressionRegistry);

        assertThatThrownBy(() -> service.delete("sub-1"))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void update_rejects_invalid_filter_expression() {
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var update = new SubscriptionUpdate(null, null,
                List.of(new MvelExpressionEvaluator("(")), null, null, null, null);

        assertThatThrownBy(() -> service.update("sub-1", update))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid filter expression");
        assertThat(store.lastUpdate).isNull();
    }

    @Test
    void update_accepts_valid_filter_expression() {
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var update = new SubscriptionUpdate(null, null,
                List.of(new MvelExpressionEvaluator("priority > 3")), null, null, null, null);

        assertThat(service.update("sub-1", update)).isPresent();
        assertThat(store.lastUpdate).isEqualTo(update);
    }

    @Test
    void update_system_scope_rejects_empty_targets() {
        store.systemSubscription = true;
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var update = new SubscriptionUpdate(null, null, null, List.of(), null, null, null);

        assertThatThrownBy(() -> service.update("sub-1", update))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SYSTEM scope requires explicit targets");
        assertThat(store.lastUpdate).isNull();
    }

    @Test
    void update_system_scope_rejects_me_filter() {
        store.systemSubscription = true;
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var update = new SubscriptionUpdate(null, null,
                List.of(new MvelExpressionEvaluator("assignee == $me")), null, null, null, null);

        assertThatThrownBy(() -> service.update("sub-1", update))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("$me filter not allowed for SYSTEM scope");
        assertThat(store.lastUpdate).isNull();
    }

    @Test
    void update_system_scope_keeps_existing_targets_when_not_patched() {
        store.systemSubscription = true;
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var update = new SubscriptionUpdate("renamed", null, null, null, null, null, null);

        assertThat(service.update("sub-1", update)).isPresent();
        assertThat(store.lastUpdate).isEqualTo(update);
    }

    @Test
    void update_user_scope_allows_me_filter() {
        var service = new SubscriptionService(store, principal, expressionRegistry);
        var update = new SubscriptionUpdate(null, null,
                List.of(new MvelExpressionEvaluator("assignee == $me")), null, null, null, null);

        assertThat(service.update("sub-1", update)).isPresent();
    }

    static class StubStore implements SubscriptionStore {
        SubscriptionInput lastInput;
        SubscriptionUpdate lastUpdate;
        boolean systemSubscription = false;

        @Override
        public Subscription store(SubscriptionInput input) {
            lastInput = input;
            return new Subscription("sub-1", input.ownerId(), input.tenancyId(),
                    input.name(), input.eventType(), input.filters(), input.targets(),
                    input.includeActor(), input.template(), input.enabled(), input.scope(),
                    Instant.now(), Instant.now());
        }

        @Override
        public Optional<Subscription> findById(String id, String ownerId, String tenancyId) {
            if ("sub-1".equals(id)) {
                return Optional.of(new Subscription(id, ownerId, tenancyId, "test", "evt",
                        List.of(),
                        systemSubscription ? List.of(new NotificationTarget(TargetType.GROUP, "ops")) : List.of(),
                        false, TEMPLATE, true,
                        systemSubscription ? SubscriptionScope.SYSTEM : SubscriptionScope.USER,
                        Instant.now(), Instant.now()));
            }
            return Optional.empty();
        }

        @Override
        public SubscriptionPage find(SubscriptionQuery query) {
            return new SubscriptionPage(List.of(), null);
        }

        @Override
        public Optional<Subscription> update(String id, String ownerId, String tenancyId, SubscriptionUpdate update) {
            lastUpdate = update;
            return findById(id, ownerId, tenancyId);
        }

        @Override
        public boolean delete(String id, String ownerId, String tenancyId) {
            return "sub-1".equals(id);
        }

        @Override
        public Stream<Subscription> findAllEnabled() {
            return Stream.empty();
        }
    }
}
