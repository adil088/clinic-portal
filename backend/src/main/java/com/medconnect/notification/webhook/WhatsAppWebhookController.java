package com.medconnect.notification.webhook;

import com.medconnect.common.config.AppProperties;
import com.medconnect.common.messaging.Queues;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Checks the signature and stores the payload on a queue; WhatsAppWebhookProcessor does the work. */
@Hidden
@RestController
@RequestMapping("/webhooks/whatsapp")
public class WhatsAppWebhookController {
    private final String appSecret;
    private final String verifyToken;
    private final RabbitTemplate rabbit;

    public WhatsAppWebhookController(AppProperties props, RabbitTemplate rabbit) {
        this.appSecret = props.messaging().whatsapp().appSecret();
        this.verifyToken = props.messaging().whatsapp().verifyToken();
        this.rabbit = rabbit;
    }

    /** Meta calls this once when the webhook URL is registered. */
    @GetMapping(produces = MediaType.TEXT_PLAIN_VALUE)
    ResponseEntity<String> verify(@RequestParam("hub.mode") String mode,
                                  @RequestParam("hub.verify_token") String token,
                                  @RequestParam("hub.challenge") String challenge) {
        boolean ok = "subscribe".equals(mode) && StringUtils.hasText(verifyToken) && constantTimeEquals(verifyToken, token);
        return ok ? ResponseEntity.ok(challenge) : ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    @PostMapping
    ResponseEntity<Void> receive(@RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
                                 @RequestBody byte[] body) {
        if (!StringUtils.hasText(appSecret) || signature == null
                || !constantTimeEquals("sha256=" + hmac(body), signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        // answer 200 only once the broker has the payload; otherwise Meta delivers it again
        rabbit.invoke(channel -> {
            channel.send(Queues.EXCHANGE, Queues.WHATSAPP_WEBHOOK,
                    MessageBuilder.withBody(body).setContentType(MediaType.APPLICATION_JSON_VALUE).build());
            channel.waitForConfirmsOrDie(5_000);
            return null;
        });
        return ResponseEntity.ok().build();
    }

    private String hmac(byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
