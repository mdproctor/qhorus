package io.casehub.qhorus.runtime.spring;

import io.casehub.platform.api.expression.ExpressionEngineRegistry;
import io.casehub.platform.api.identity.CurrentPrincipal;
import io.casehub.platform.api.preferences.PreferenceProvider;
import io.casehub.qhorus.api.delivery.DeliveryAttemptStore;
import io.casehub.qhorus.api.delivery.DeliveryChannelDescriptor;
import io.casehub.qhorus.api.delivery.DeliveryChannelRegistry;
import io.casehub.qhorus.api.delivery.EngagementCallbackHandler;
import io.casehub.qhorus.api.subscription.EventTypeRegistry;
import io.casehub.qhorus.api.subscription.SubscriptionStore;
import io.casehub.qhorus.notification.dispatch.EngagementCallbackService;
import io.casehub.qhorus.notification.dispatch.EngagementRecorder;
import io.casehub.qhorus.subscription.EventTypeService;
import io.casehub.qhorus.subscription.SubscriptionService;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

import java.util.Map;
import java.util.stream.Collectors;

@AutoConfiguration
public class NotificationAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(EventTypeRegistry.class)
    public EventTypeService eventTypeService(EventTypeRegistry registry) {
        return new EventTypeService(registry);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(SubscriptionStore.class)
    public SubscriptionService subscriptionService(SubscriptionStore store,
                                                   CurrentPrincipal principal,
                                                   ExpressionEngineRegistry expressionRegistry) {
        return new SubscriptionService(store, principal, expressionRegistry);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean({DeliveryAttemptStore.class, EngagementRecorder.class})
    public EngagementCallbackService engagementCallbackService(
            DeliveryAttemptStore store,
            EngagementRecorder recorder,
            CurrentPrincipal principal,
            ObjectProvider<EngagementCallbackHandler> handlers,
            PreferenceProvider preferenceProvider) {
        Map<String, EngagementCallbackHandler> handlerMap = handlers.stream()
                .collect(Collectors.toMap(EngagementCallbackHandler::channelId, h -> h));
        return new EngagementCallbackService(store, recorder, principal, handlerMap, preferenceProvider);
    }

    @Bean
    @ConditionalOnBean(DeliveryChannelRegistry.class)
    @ConditionalOnClass(name = "org.springframework.boot.health.contributor.HealthIndicator")
    public HealthIndicator deliveryChannelHealthIndicator(DeliveryChannelRegistry registry) {
        return () -> {
            var channels = registry.discover();
            if (channels.isEmpty()) {
                return Health.down().withDetail("channelCount", 0).build();
            }
            var ids = channels.stream().map(DeliveryChannelDescriptor::channelId).toList();
            return Health.up()
                    .withDetail("channelCount", channels.size())
                    .withDetail("channels", ids)
                    .build();
        };
    }

    @Bean
    @ConditionalOnBean({DeliveryChannelRegistry.class, MeterRegistry.class})
    public Object deliveryChannelGaugeRegistrar(DeliveryChannelRegistry registry,
                                                MeterRegistry meterRegistry) {
        Gauge.builder("casehub.qhorus.delivery.channels.registered",
                      registry, r -> r.discover().size())
             .register(meterRegistry);
        return new Object();
    }
}
