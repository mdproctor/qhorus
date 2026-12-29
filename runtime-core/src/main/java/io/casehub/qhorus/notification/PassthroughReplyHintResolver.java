package io.casehub.qhorus.notification;

import io.casehub.qhorus.api.notification.NotificationInput;
import io.casehub.qhorus.api.notification.ReplyHint;
import io.casehub.qhorus.api.notification.ReplyHintResolver;

public class PassthroughReplyHintResolver implements ReplyHintResolver {
    @Override
    public ReplyHint resolve(NotificationInput input) {
        return input.replyHint();
    }
}
