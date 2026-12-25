package com.medconnect.notification.channel;

import com.medconnect.common.mail.MailService;
import java.util.List;

/**
 * text is the rendered template for channels without provider-side templates. documentKey may be null.
 * mailSender is null for emails in the name of the portal itself.
 */
public record OutboundMessage(String to, String providerTemplate, String language, List<String> params,
                              String subject, String text, String documentKey, String documentFileName,
                              String senderPhoneNumberId, MailService.Sender mailSender) {}
