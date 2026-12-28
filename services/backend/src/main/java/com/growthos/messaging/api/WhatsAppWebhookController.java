package com.growthos.messaging.api;

import com.growthos.messaging.internal.MessagingDtos;
import com.growthos.messaging.internal.MessagingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Official Meta WhatsApp Business Platform webhook endpoint.
 * Verifies raw-body X-Hub-Signature-256 HMAC-SHA256 before parsing or persisting.
 */
@RestController
@RequestMapping("/api/v1/webhooks/whatsapp")
public class WhatsAppWebhookController {

    private final MessagingService messagingService;

    public WhatsAppWebhookController(MessagingService messagingService) {
        this.messagingService = messagingService;
    }

    @GetMapping("/{channelKey}")
    public ResponseEntity<String> verify(
            @PathVariable String channelKey,
            @RequestParam("hub.mode") String mode,
            @RequestParam("hub.verify_token") String verifyToken,
            @RequestParam("hub.challenge") String challenge
    ) {
        if (!messagingService.verifyWebhookChallenge(channelKey, mode, verifyToken)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Verification failed");
        }
        return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(challenge);
    }

    @PostMapping("/{channelKey}")
    public ResponseEntity<?> receive(
            @PathVariable String channelKey,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody byte[] rawBody
    ) {
        try {
            MessagingDtos.WebhookProcessResponse response = messagingService.processWebhook(channelKey, rawBody, signature);
            return ResponseEntity.ok(response);
        } catch (RuntimeException ex) {
            if (ex.getClass().getSimpleName().equals("WebhookSignatureException")) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                        .body("{\"title\":\"Unauthorized\",\"status\":401,\"detail\":\"Invalid webhook signature.\"}");
            }
            throw ex;
        }
    }
}
