package com.medconnect.notification.channel;

import java.util.List;

/** text is the rendered template for channels without provider-side templates. documentKey may be null. */
public record OutboundMessage(String to, String providerTemplate, String language, List<String> params,
                              String subject, String text, String documentKey, String documentFileName,
                              String senderPhoneNumberId) {}
