package com.medconnect.notification.channel;

import com.medconnect.notification.Channel;

/** One implementation per provider; exactly one bean may serve a channel. */
public interface MessageChannelSender {
    Channel channel();

    SendResult send(OutboundMessage message);
}
