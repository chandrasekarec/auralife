package com.auralife.api.service;

import com.auralife.api.entity.Appointment;
import com.auralife.api.entity.AppointmentStatus;
import com.auralife.api.entity.NotificationDelivery;
import com.auralife.api.repository.AppointmentConsentRepository;
import com.auralife.api.repository.AppointmentRepository;
import com.auralife.api.repository.NotificationDeliveryRepository;
import com.auralife.api.time.IndiaTime;
import jakarta.mail.internet.MimeMessage;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationDeliveryRepository deliveryRepository;
    private final JdbcTemplate jdbc;
    private final AppointmentConsentRepository consentRepository;
    private final AppointmentRepository appointmentRepository;
    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper;
    private final CommunicationCentreService communication;
    private final NotificationMonitoringService monitoring;
    private final boolean emailEnabled;
    private final String adminEmails;
    private final boolean whatsappEnabled;
    private final String adminWhatsAppNumbers;
    private final String whatsappPhoneNumberId;
    private final String whatsappAccessToken;
    private final String whatsappApiVersion;
    private final String whatsappLanguage;
    private final String bookingTemplate;
    private final String confirmationTemplate;
    private final String rescheduleTemplate;
    private final String cancellationTemplate;
    private final String reminderTemplate;
    private final String adminNewTemplate;
    private final String adminCancellationTemplate;
    private final String mailFrom;
    private final boolean smsEnabled;
    private final String smsAccountSid;
    private final String smsAuthToken;
    private final String smsFromNumber;
    private final String smsApiBaseUrl;

    public NotificationService(
        NotificationDeliveryRepository deliveryRepository,
        JdbcTemplate jdbc,
        AppointmentConsentRepository consentRepository,
        AppointmentRepository appointmentRepository,
        JavaMailSender mailSender,
        ObjectMapper objectMapper,
        CommunicationCentreService communication,
        NotificationMonitoringService monitoring,
        @Value("${app.notifications.email-enabled:false}") boolean emailEnabled,
        @Value("${app.notifications.admin-email-recipients:}") String adminEmails,
        @Value("${app.notifications.whatsapp-enabled:false}") boolean whatsappEnabled,
        @Value("${app.notifications.admin-whatsapp-recipients:}") String adminWhatsAppNumbers,
        @Value("${app.notifications.whatsapp.phone-number-id:}") String whatsappPhoneNumberId,
        @Value("${app.notifications.whatsapp.access-token:}") String whatsappAccessToken,
        @Value("${app.notifications.whatsapp.api-version:v23.0}") String whatsappApiVersion,
        @Value("${app.notifications.whatsapp.language:en}") String whatsappLanguage,
        @Value("${app.notifications.whatsapp.booking-template:auralife_booking_received}") String bookingTemplate,
        @Value("${app.notifications.whatsapp.confirmation-template:auralife_booking_confirmed}") String confirmationTemplate,
        @Value("${app.notifications.whatsapp.reschedule-template:auralife_booking_rescheduled}") String rescheduleTemplate,
        @Value("${app.notifications.whatsapp.cancellation-template:auralife_booking_cancelled}") String cancellationTemplate,
        @Value("${app.notifications.whatsapp.reminder-template:auralife_booking_reminder}") String reminderTemplate,
        @Value("${app.notifications.whatsapp.admin-new-template:auralife_admin_new_booking}") String adminNewTemplate,
        @Value("${app.notifications.whatsapp.admin-cancellation-template:auralife_admin_booking_cancelled}") String adminCancellationTemplate,
        @Value("${spring.mail.from:no-reply@auralife.com}") String mailFrom,
        @Value("${app.notifications.sms-enabled:false}") boolean smsEnabled,
        @Value("${app.notifications.sms.account-sid:}") String smsAccountSid,
        @Value("${app.notifications.sms.auth-token:}") String smsAuthToken,
        @Value("${app.notifications.sms.from-number:}") String smsFromNumber,
        @Value("${app.notifications.sms.api-base-url:https://api.twilio.com/2010-04-01}") String smsApiBaseUrl
    ) {
        this.deliveryRepository = deliveryRepository;
        this.jdbc = jdbc;
        this.consentRepository = consentRepository;
        this.appointmentRepository = appointmentRepository;
        this.mailSender = mailSender;
        this.objectMapper = objectMapper;
        this.communication = communication;
        this.monitoring = monitoring;
        this.emailEnabled = emailEnabled;
        this.adminEmails = adminEmails;
        this.whatsappEnabled = whatsappEnabled;
        this.adminWhatsAppNumbers = adminWhatsAppNumbers;
        this.whatsappPhoneNumberId = whatsappPhoneNumberId;
        this.whatsappAccessToken = whatsappAccessToken;
        this.whatsappApiVersion = whatsappApiVersion;
        this.whatsappLanguage = whatsappLanguage;
        this.bookingTemplate = bookingTemplate;
        this.confirmationTemplate = confirmationTemplate;
        this.rescheduleTemplate = rescheduleTemplate;
        this.cancellationTemplate = cancellationTemplate;
        this.reminderTemplate = reminderTemplate;
        this.adminNewTemplate = adminNewTemplate;
        this.adminCancellationTemplate = adminCancellationTemplate;
        this.mailFrom = mailFrom;
        this.smsEnabled = smsEnabled;
        this.smsAccountSid = smsAccountSid;
        this.smsAuthToken = smsAuthToken;
        this.smsFromNumber = smsFromNumber;
        this.smsApiBaseUrl = smsApiBaseUrl;
    }

    @Transactional
    public void enqueueAppointmentEvent(Appointment appointment, String eventType) {
        String executionId = monitoring.startAutomationExecution(null, eventType,
            appointment.getCustomer().getId(), null, appointment.getId(), null);
        try {
            boolean emailConsent = consentRepository.existsByAppointmentIdAndConsentType(
                appointment.getId(), "EMAIL_NOTIFICATIONS");
            boolean whatsappConsent = consentRepository.existsByAppointmentIdAndConsentType(
                appointment.getId(), "WHATSAPP_NOTIFICATIONS");
            if ("FREE_TRIAL".equals(appointment.getBookingType().name())) {
                emailConsent = customerConsent(appointment.getCustomer().getId(), "EMAIL");
                whatsappConsent = customerConsent(appointment.getCustomer().getId(), "WHATSAPP");
            }

            String recipientEmail = appointment.getCustomer().getGuestEmail();
            if (emailConsent && StringUtils.hasText(recipientEmail)
                && communication.automationEnabled(eventType, "EMAIL")) {
                enqueueEmail(appointment, eventType, recipientEmail.trim());
            }

            if (whatsappConsent
                && communication.automationEnabled(eventType, "WHATSAPP")) {
                enqueueWhatsApp(appointment, eventType, appointment.getCustomer().getPhoneE164());
            }

            if (customerConsent(appointment.getCustomer().getId(), "SMS")
                && communication.automationEnabled(eventType, "SMS")) {
                enqueueSms(appointment, eventType, appointment.getCustomer().getPhoneE164());
            }

            if (inAppEnabled(appointment.getCustomer().getId())
                && communication.automationEnabled(eventType, "IN_APP")) {
                enqueueInApp(appointment, eventType);
            }

            if ("RESCHEDULED".equals(eventType)) {
                enqueueHealerRescheduleNotice(appointment);
            }

            if (eventType.equals("BOOKING_RECEIVED")) {
                enqueueAdmin(appointment, "ADMIN_NEW_BOOKING");
            } else if (eventType.equals("CANCELLATION")) {
                enqueueAdmin(appointment, "ADMIN_CANCELLATION");
            }
            monitoring.completeAutomationExecution(executionId, "COMPLETED", "SUCCESS",
                null, "PASSED", "VALID",
                monitoring.notificationIdsForExecution(executionId));
        } catch (RuntimeException exception) {
            monitoring.completeAutomationExecution(executionId, "FAILED", "ERROR",
                exception.getMessage(), "FAILED", "UNKNOWN",
                monitoring.notificationIdsForExecution(executionId));
            throw exception;
        }
    }

    @Scheduled(cron = "${app.notifications.feedback-follow-up-cron:0 30 9 * * *}",
        zone = "Asia/Kolkata")
    @Transactional
    public void enqueueFeedbackFollowUps() {
        List<Map<String, Object>> pending = jdbc.query("""
            SELECT nd.id,nd.customer_id,c.full_name,c.guest_email,c.phone_e164,
                   nd.case_episode_id,nd.session_id
            FROM auralife.notification_deliveries nd
            JOIN auralife.customers c ON c.id=nd.customer_id
            WHERE nd.category='CUSTOMER_FEEDBACK_REQUEST'
              AND nd.response_received_at IS NULL
              AND nd.created_at <= now() - interval '24 hours'
              AND NOT EXISTS (
                SELECT 1 FROM auralife.notification_deliveries follow_up
                WHERE follow_up.idempotency_key =
                  'email:feedback-follow-up:' || nd.id::text
              )
            """, (rs, rowNum) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", rs.getObject("id", UUID.class));
                row.put("customerId", rs.getObject("customer_id", UUID.class));
                row.put("customerName", rs.getString("full_name"));
                row.put("email", rs.getString("guest_email"));
                row.put("phone", rs.getString("phone_e164"));
                row.put("caseEpisodeId", rs.getObject("case_episode_id", UUID.class));
                row.put("sessionId", rs.getObject("session_id", UUID.class));
                return row;
            });
        for (Map<String, Object> item : pending) {
            UUID customerId = (UUID) item.get("customerId");
            String customerName = (String) item.get("customerName");
            UUID sessionId = (UUID) item.get("sessionId");
            UUID entityId = sessionId == null ? (UUID) item.get("id") : sessionId;
            enqueueCustomerEvent(
                customerId, customerName, (String) item.get("email"),
                (String) item.get("phone"), (UUID) item.get("caseEpisodeId"),
                entityId, sessionId == null ? "NOTIFICATION_DELIVERY" : "THERAPY_SESSION",
                "FEEDBACK_PENDING", "Your AuraLife feedback follow-up",
                "Dear " + customerName + ", please share your session feedback.",
                "feedback-follow-up:" + item.get("id"),
                Map.of("customerName", customerName,
                    "feedbackLink", "https://auralife.in/feedback"));
        }
    }

    @Transactional
    public void enqueueWorkflowEmail(String recipient, String subject, String text,
        String idempotencyKey) {
        if (!StringUtils.hasText(recipient)) return;
        if (deliveryRepository.findByIdempotencyKey(idempotencyKey).isPresent()) return;
        deliveryRepository.save(new NotificationDelivery(
            null, "EMAIL", "APPROVAL_EVENT", recipient.trim(), subject, text, null,
            idempotencyKey));
        jdbc.update("""
            UPDATE auralife.notification_deliveries
            SET source='WORKFLOW',category='APPROVAL_EVENT'
            WHERE idempotency_key=?
            """, idempotencyKey);
    }

    private void enqueueHealerRescheduleNotice(Appointment appointment) {
        if (appointment.getHealerId() == null || appointment.getScheduledStartAt() == null) return;
        String recipient = jdbc.query("""
            SELECT u.email
            FROM auralife.healers h
            JOIN auralife.users u ON u.id = h.user_id
            WHERE h.id = ?
            """, rs -> rs.next() ? rs.getString("email") : null, appointment.getHealerId());
        if (!StringUtils.hasText(recipient)) return;
        String subject = "Appointment schedule changed — " + appointment.getBookingReference();
        String text = "An appointment assigned to you has been rescheduled.\n"
            + "Booking reference: " + appointment.getBookingReference() + "\n"
            + "New appointment time: " + scheduledTime(appointment) + "\n"
            + "Please check your AuraLife schedule for details.";
        String key = "healer-rescheduled:" + appointment.getId() + ":"
            + appointment.getHealerId() + ":" + appointment.getScheduledStartAt();
        enqueueWorkflowEmail(recipient, subject, text, key);
    }

    @Transactional
    public void enqueueAutomationNotification(UUID customerId, UUID caseEpisodeId,
        UUID entityId, String channel, String eventType, String recipient, String subject,
        String text, String idempotencyKey) {
        if (!StringUtils.hasText(recipient)) return;
        Boolean consent = jdbc.queryForObject("""
            SELECT EXISTS(
              SELECT 1 FROM auralife.customer_consent_records
              WHERE customer_id=? AND channel=? AND accepted=true AND revoked_at IS NULL
            )
            """, Boolean.class, customerId, channel);
        if (!Boolean.TRUE.equals(consent)) return;
        if (deliveryRepository.findByIdempotencyKey(idempotencyKey).isPresent()) return;
        NotificationDelivery delivery = deliveryRepository.save(new NotificationDelivery(
            null, channel, eventType, recipient.trim(), subject, text, null, idempotencyKey));
        jdbc.update("""
            UPDATE auralife.notification_deliveries
            SET customer_id=?,case_episode_id=?,entity_type=?,entity_id=?,
                source='AUTOMATION',category=?
            WHERE id=?
            """, customerId, caseEpisodeId, "HEALING_CHECKPOINT", entityId,
            eventType, delivery.getId());
    }

    @Transactional
    public void enqueueCustomerEvent(UUID customerId, String customerName,
        String email, String phone, UUID caseEpisodeId, UUID entityId,
        String entityType, String eventType, String subject, String text,
        String idempotencyKey, Map<String, String> placeholders) {
        if (customerConsent(customerId, "EMAIL") && StringUtils.hasText(email)
            && communication.automationEnabled(eventType, "EMAIL")) {
            String renderedText = text;
            String renderedSubject = subject;
            String templateCode = communication.templateCode(eventType, "EMAIL");
            if (StringUtils.hasText(templateCode)) {
                try {
                    Map<String, Object> rendered = communication.renderTemplate(
                        templateCode, "EMAIL", communication.languageForCustomer(customerId),
                        placeholders);
                    renderedSubject = (String) rendered.get("subject");
                    renderedText = (String) rendered.get("body");
                } catch (Exception exception) {
                    log.warn("Could not render customer communication template code={} event={}",
                        templateCode, eventType, exception);
                }
            }
            enqueueUniqueForCustomer(customerId, caseEpisodeId, entityId, entityType,
                "EMAIL", eventType, email.trim(), renderedSubject, renderedText,
                emailHtmlText(renderedSubject, renderedText),
                "email:" + idempotencyKey);
        }
        if (customerConsent(customerId, "WHATSAPP") && StringUtils.hasText(phone)
            && communication.automationEnabled(eventType, "WHATSAPP")) {
            enqueueUniqueForCustomer(customerId, caseEpisodeId, entityId, entityType,
                "WHATSAPP", eventType, phone.trim(), subject, text, null,
                "whatsapp:" + idempotencyKey);
        }
        if (customerConsent(customerId, "SMS") && StringUtils.hasText(phone)
            && communication.automationEnabled(eventType, "SMS")) {
            enqueueUniqueForCustomer(customerId, caseEpisodeId, entityId, entityType,
                "SMS", eventType, phone.trim(), subject, text, null,
                "sms:" + idempotencyKey);
        }
        if (inAppEnabled(customerId)
            && communication.automationEnabled(eventType, "IN_APP")) {
            UUID userId = jdbc.query("""
                SELECT u.id FROM auralife.users u
                JOIN auralife.customers c ON c.user_id=u.id
                WHERE c.id=?
                """, (rs, rowNum) -> rs.getObject("id", UUID.class), customerId)
                .stream().findFirst().orElse(null);
            if (userId != null) {
                enqueueUniqueForCustomer(customerId, caseEpisodeId, entityId, entityType,
                    "IN_APP", eventType, userId.toString(), subject, text, null,
                    "in-app:" + idempotencyKey);
            }
        }
    }

    private void enqueueAdmin(Appointment appointment, String eventType) {
        for (String recipient : splitRecipients(adminEmails)) {
            String subject = eventType.equals("ADMIN_NEW_BOOKING")
                ? "New AuraLife appointment request"
                : "AuraLife appointment cancelled";
            enqueueEmail(appointment, eventType, recipient, subject);
        }
        for (String recipient : splitRecipients(adminWhatsAppNumbers)) {
            enqueueWhatsApp(appointment, eventType, recipient);
        }
    }

    private void enqueueEmail(Appointment appointment, String eventType, String recipient) {
        String subject = emailSubject(appointment, eventType);
        enqueueEmail(appointment, eventType, recipient, subject);
    }

    private void enqueueEmail(Appointment appointment, String eventType, String recipient, String subject) {
        String text = emailText(appointment, eventType);
        String renderedSubject = subject;
        String templateCode = communication.templateCode(eventType, "EMAIL");
        if (StringUtils.hasText(templateCode)) {
            try {
                Map<String, Object> rendered = communication.renderTemplate(
                    templateCode, "EMAIL",
                    communication.languageForCustomer(appointment.getCustomer().getId()),
                    placeholders(appointment, eventType));
                renderedSubject = (String) rendered.get("subject");
                text = (String) rendered.get("body");
            } catch (Exception exception) {
                log.warn("Could not render communication template code={} event={}",
                    templateCode, eventType, exception);
            }
        }
        String html = emailHtmlText(renderedSubject, text);
        enqueueUnique(appointment, "EMAIL", eventType, recipient, renderedSubject, text, html,
            appointmentIdempotencyKey("email", appointment, eventType));
    }

    private void enqueueWhatsApp(Appointment appointment, String eventType, String recipient) {
        String subject = "AuraLife " + eventType.toLowerCase().replace('_', ' ');
        String text = emailText(appointment, eventType);
        enqueueUnique(appointment, "WHATSAPP", eventType, recipient, subject, text, null,
            appointmentIdempotencyKey("whatsapp", appointment, eventType));
    }

    private void enqueueSms(Appointment appointment, String eventType, String recipient) {
        String text = emailText(appointment, eventType);
        String templateCode = communication.templateCode(eventType, "SMS");
        if (StringUtils.hasText(templateCode)) {
            try {
                Map<String, Object> rendered = communication.renderTemplate(
                    templateCode, "SMS",
                    communication.languageForCustomer(appointment.getCustomer().getId()),
                    placeholders(appointment, eventType));
                text = (String) rendered.get("body");
            } catch (Exception exception) {
                log.warn("Could not render SMS template code={} event={}",
                    templateCode, eventType, exception);
            }
        }
        enqueueUnique(appointment, "SMS", eventType, recipient,
            "AuraLife " + eventType.toLowerCase().replace('_', ' '),
            text, null, appointmentIdempotencyKey("sms", appointment, eventType));
    }

    private void enqueueInApp(Appointment appointment, String eventType) {
        UUID userId = jdbc.query("""
            SELECT u.id FROM auralife.users u
            JOIN auralife.customers c ON c.user_id=u.id
            WHERE c.id=?
            """, (rs, rowNum) -> rs.getObject("id", UUID.class),
            appointment.getCustomer().getId()).stream().findFirst().orElse(null);
        if (userId == null) return;
        enqueueUnique(appointment, "IN_APP", eventType, userId.toString(),
            "AuraLife " + eventType.toLowerCase().replace('_', ' '),
            emailText(appointment, eventType), null,
            appointmentIdempotencyKey("in-app", appointment, eventType));
    }

    private String appointmentIdempotencyKey(String channel, Appointment appointment,
        String eventType) {
        return appointmentIdempotencyKey(channel, appointment.getId(), eventType,
            appointment.getScheduledStartAt() == null
                ? null : appointment.getScheduledStartAt().toInstant());
    }

    static String appointmentIdempotencyKey(String channel, UUID appointmentId,
        String eventType, Instant scheduledStartAt) {
        String key = channel + ":" + eventType + ":" + appointmentId;
        return eventType.startsWith("REMINDER") && scheduledStartAt != null
            ? key + ":" + scheduledStartAt : key;
    }

    private void enqueueUnique(Appointment appointment, String channel, String eventType, String recipient,
                               String subject, String text, String html, String idempotencyKey) {
        if (deliveryRepository.findByIdempotencyKey(idempotencyKey).isPresent()) return;
        NotificationDelivery saved = deliveryRepository.save(new NotificationDelivery(
            appointment, channel, eventType, recipient, subject, text, html, idempotencyKey));
        jdbc.update("""
            UPDATE auralife.notification_deliveries
            SET customer_id=?,session_id=(
                  SELECT id FROM auralife.therapy_sessions WHERE appointment_id=?
                ),category=?,source='AUTOMATION',template_code=?,
                scheduled_at=(SELECT scheduled_start_at FROM auralife.appointments WHERE id=?)
            WHERE id=?
            """, appointment.getCustomer().getId(), appointment.getId(),
            categoryForEvent(eventType), communication.templateCode(eventType, channel),
            appointment.getId(), saved.getId());
    }

    private void enqueueUniqueForCustomer(UUID customerId, UUID caseEpisodeId,
        UUID entityId, String entityType, String channel, String eventType,
        String recipient, String subject, String text, String html,
        String idempotencyKey) {
        if (deliveryRepository.findByIdempotencyKey(idempotencyKey).isPresent()) return;
        NotificationDelivery saved = deliveryRepository.save(new NotificationDelivery(
            null, channel, eventType, recipient, subject, text, html, idempotencyKey));
        jdbc.update("""
            UPDATE auralife.notification_deliveries
            SET customer_id=?,case_episode_id=?,entity_type=?,entity_id=?,
                session_id=CASE WHEN ?='THERAPY_SESSION' THEN ? ELSE session_id END,
                source='AUTOMATION',category=?,template_code=?
            WHERE id=?
            """, customerId, caseEpisodeId, entityType, entityId,
            entityType, entityId,
            categoryForEvent(eventType), communication.templateCode(eventType, channel),
            saved.getId());
    }

    @Scheduled(fixedDelayString = "${app.notifications.retry-delay-ms:60000}")
    @Transactional
    public void processDueDeliveries() {
        for (NotificationDelivery delivery : deliveryRepository.findDueDeliveries(
            Instant.now(), PageRequest.of(0, 50))) {
            long started = System.nanoTime();
            delivery.markProcessing();
            delivery.markProvider(providerName(delivery.getChannel()));
            deliveryRepository.save(delivery);
            try {
                if (!channelEnabled(delivery.getChannel())) {
                    delivery.markSkipped("Communication channel is disabled.");
                    deliveryRepository.save(delivery);
                    recordAttempt(delivery, "SKIPPED", null, null, null,
                        "Communication channel is disabled.", started);
                    continue;
                }
                if (!eligibleForSend(delivery)) {
                    delivery.markCancelled("Notification is obsolete or no longer eligible.");
                    deliveryRepository.save(delivery);
                    recordAttempt(delivery, "CANCELLED", null, null, null,
                        "Notification is obsolete or no longer eligible.", started);
                    continue;
                }
                if (!consentValid(delivery)) {
                    delivery.markSkipped("Customer consent is no longer valid.");
                    deliveryRepository.save(delivery);
                    recordAttempt(delivery, "SKIPPED", null, null, null,
                        "Customer consent is no longer valid.", started);
                    continue;
                }
                if (delivery.getChannel().equals("EMAIL")) {
                    deliverEmail(delivery);
                } else if (delivery.getChannel().equals("SMS")) {
                    deliverSms(delivery);
                } else if (delivery.getChannel().equals("WHATSAPP")) {
                    deliverWhatsApp(delivery);
                } else if (delivery.getChannel().equals("IN_APP")) {
                    deliverInApp(delivery);
                }
                recordAttempt(delivery, delivery.getStatus(),
                    delivery.getProviderResponseStatus(),
                    delivery.getProviderResponseCategory(), null, null, started);
            } catch (Exception exception) {
                delivery.markFailure(exception.getMessage(),
                    failureCategory(exception), providerErrorCode(exception));
                deliveryRepository.save(delivery);
                recordAttempt(delivery, "FAILED",
                    delivery.getProviderResponseStatus(),
                    delivery.getProviderResponseCategory(),
                    delivery.getProviderErrorCode(), exception.getMessage(), started);
                log.warn("Notification delivery failed id={} channel={} event={} attempt={}",
                    delivery.getId(), delivery.getChannel(), delivery.getEventType(), delivery.getAttempts());
            }
        }
    }

    private void recordAttempt(NotificationDelivery delivery, String status,
            String providerResponseStatus, String providerResponseCategory,
            String providerErrorCode, String errorMessage, long started) {
            long durationMs = Math.max(0L, (System.nanoTime() - started) / 1_000_000L);
            monitoring.recordAttempt(delivery.getId(), delivery.getAttempts(), status,
                providerResponseStatus, providerResponseCategory, providerErrorCode,
                errorMessage, null, durationMs);
            monitoring.recordProviderHealth(providerName(delivery.getChannel()),
                delivery.getChannel(), providerHealthStatus(status, errorMessage),
                durationMs, !"FAILED".equals(status) && !"SKIPPED".equals(status)
                    && !"CANCELLED".equals(status), Map.of(
                    "notificationId", delivery.getId().toString(),
                    "status", status
                ));
        }

        private boolean eligibleForSend(NotificationDelivery delivery) {
            if (!delivery.getEventType().startsWith("REMINDER")) return true;
            Appointment appointment = delivery.getAppointment();
            if (appointment == null) return true;
            if (appointment.getStatus() != AppointmentStatus.CONFIRMED
                && appointment.getStatus() != AppointmentStatus.RESCHEDULED) {
                return false;
            }
            if (delivery.getScheduledAt() != null
                && appointment.getScheduledStartAt() != null
                && !delivery.getScheduledAt().equals(
                    appointment.getScheduledStartAt().toInstant())) {
                return false;
            }
            return true;
        }

        private boolean consentValid(NotificationDelivery delivery) {
            if (delivery.getEventType().startsWith("ADMIN")) return true;
            UUID customerId = jdbc.query("""
                SELECT customer_id FROM auralife.notification_deliveries WHERE id=?
                """, (rs, rowNum) -> rs.getObject("customer_id", UUID.class),
                delivery.getId()).stream().findFirst().orElse(null);
            if (customerId == null) return false;
            if ("IN_APP".equals(delivery.getChannel())) {
                Boolean enabled = jdbc.query("""
                    SELECT enabled FROM auralife.communication_preferences
                    WHERE customer_id=? AND channel='IN_APP'
                    """, (rs, rowNum) -> rs.getBoolean("enabled"), customerId)
                    .stream().findFirst().orElse(false);
                return Boolean.TRUE.equals(enabled);
            }
            Boolean consent = jdbc.queryForObject("""
                SELECT EXISTS(
                  SELECT 1 FROM auralife.customer_consent_records
                  WHERE customer_id=? AND channel=? AND accepted=true
                    AND revoked_at IS NULL
                )
                """, Boolean.class, customerId, delivery.getChannel());
            return Boolean.TRUE.equals(consent);
        }

        private String failureCategory(Exception exception) {
            String message = exception.getMessage() == null
                ? "" : exception.getMessage().toLowerCase();
            if (message.contains("401") || message.contains("403")
                || message.contains("authentication")) {
                return "AUTHENTICATION_FAILURE";
            }
            if (message.contains("429") || message.contains("rate limit")) {
                return "RATE_LIMIT_EXCEEDED";
            }
            if (message.contains("timeout") || message.contains("timed out")) {
                return "NETWORK_TIMEOUT";
            }
            if (message.contains("http 5") || message.contains("provider outage")) {
                return "PROVIDER_OUTAGE";
            }
            if (message.contains("http 4") || message.contains("rejected")) {
                return "PROVIDER_REJECTION";
            }
            if (message.contains("invalid") || message.contains("payload")) {
                return "INVALID_PAYLOAD";
            }
            return "UNKNOWN_ERROR";
        }

        private String providerErrorCode(Exception exception) {
            String message = exception.getMessage() == null ? "" : exception.getMessage();
            java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("HTTP ([0-9]{3})").matcher(message);
            return matcher.find() ? matcher.group(1) : null;
        }

        private String providerHealthStatus(String status, String errorMessage) {
            if ("SKIPPED".equals(status) || "CANCELLED".equals(status)) {
                return "UNKNOWN";
            }
            if ("FAILED".equals(status)) {
                String message = errorMessage == null ? "" : errorMessage.toLowerCase();
                if (message.contains("401") || message.contains("403")) {
                    return "AUTHENTICATION_ERROR";
                }
                if (message.contains("http 5") || message.contains("timeout")) {
                    return "UNAVAILABLE";
                }
                return "DEGRADED";
            }
            return "HEALTHY";
        }

        private String providerName(String channel) {
            return switch (channel) {
                case "EMAIL" -> "SMTP";
                case "WHATSAPP" -> "META_CLOUD_API";
                case "SMS" -> "TWILIO";
                case "IN_APP" -> "AURALIFE";
                default -> "UNKNOWN";
            };
        }

    @Scheduled(cron = "${app.notifications.reminder-cron:0 * * * * *}")
    @Transactional
    public void enqueueReminders() {
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        OffsetDateTime reminder24h = now.plusHours(24);
        List<AppointmentStatus> statuses = List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULED);
        for (Appointment appointment : appointmentRepository.findScheduledBetween(statuses,
            reminder24h.minusMinutes(1), reminder24h.plusMinutes(1))) {
            try {
                enqueueAppointmentEvent(appointment, "REMINDER");
            } catch (Exception exception) {
                log.error("Could not enqueue reminder for appointment {}", appointment.getBookingReference(), exception);
            }
        }
        OffsetDateTime reminder2h = now.plusHours(2);
        for (Appointment appointment : appointmentRepository.findScheduledBetween(statuses,
            reminder2h.minusMinutes(1), reminder2h.plusMinutes(1))) {
            try {
                enqueueAppointmentEvent(appointment, "REMINDER_2_HOURS");
            } catch (Exception exception) {
                log.error("Could not enqueue two-hour reminder for appointment {}", appointment.getBookingReference(), exception);
            }
        }
        for (Integer offset : communication.reminderOffsets()) {
            if (offset == null || offset == -1440 || offset == -120) continue;
            OffsetDateTime target = now.minusMinutes(offset);
            for (Appointment appointment : appointmentRepository.findScheduledBetween(
                statuses, target.minusMinutes(1), target.plusMinutes(1))) {
                try {
                    enqueueAppointmentEvent(appointment, "REMINDER_CUSTOM_" + offset);
                } catch (Exception exception) {
                    log.error("Could not enqueue custom reminder for appointment {}",
                        appointment.getBookingReference(), exception);
                }
            }
        }
    }

    private void deliverEmail(NotificationDelivery delivery) throws jakarta.mail.MessagingException {
        if (!emailEnabled) {
            delivery.markSkipped("Email notifications are disabled.");
            deliveryRepository.save(delivery);
            return;
        }
        if (!StringUtils.hasText(delivery.getRecipient())) {
            delivery.markSkipped("Email recipient is missing.");
            deliveryRepository.save(delivery);
            return;
        }
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
        helper.setFrom(mailFrom);
        helper.setTo(delivery.getRecipient());
        helper.setSubject(delivery.getSubject());
        helper.setText(delivery.getTextBody(), delivery.getHtmlBody());
        mailSender.send(message);
        delivery.markSent("smtp:" + delivery.getId());
        deliveryRepository.save(delivery);
    }

    private void deliverWhatsApp(NotificationDelivery delivery) throws Exception {
        if (!whatsappEnabled || !StringUtils.hasText(whatsappPhoneNumberId)
            || !StringUtils.hasText(whatsappAccessToken)) {
            delivery.markSkipped("WhatsApp Cloud API is not configured.");
            deliveryRepository.save(delivery);
            return;
        }
        String template = templateFor(delivery);
        Map<String, Object> templateNode = new LinkedHashMap<>();
        templateNode.put("name", template);
        templateNode.put("language", Map.of("code", whatsappLanguage));

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("messaging_product", "whatsapp");
        payload.put("to", delivery.getRecipient().replaceAll("[^0-9]", ""));
        payload.put("type", "template");
        payload.put("template", templateNode);

        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create("https://graph.facebook.com/" + whatsappApiVersion + "/"
                + whatsappPhoneNumberId + "/messages"))
            .header("Authorization", "Bearer " + whatsappAccessToken)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
            .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(
            request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("Meta Cloud API HTTP " + response.statusCode());
        }
        JsonNode body = objectMapper.readTree(response.body());
        String providerId = body.path("messages").isArray() && body.path("messages").size() > 0
            ? body.path("messages").get(0).path("id").asString(null)
            : null;
        delivery.markSent(providerId);
        deliveryRepository.save(delivery);
    }

    private void deliverSms(NotificationDelivery delivery) throws Exception {
        if (!smsEnabled || !StringUtils.hasText(smsAccountSid)
            || !StringUtils.hasText(smsAuthToken) || !StringUtils.hasText(smsFromNumber)) {
            delivery.markSkipped("SMS notifications are not configured.");
            deliveryRepository.save(delivery);
            return;
        }
        String credentials = java.util.Base64.getEncoder().encodeToString(
            (smsAccountSid + ":" + smsAuthToken).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String form = "To=" + java.net.URLEncoder.encode(delivery.getRecipient(), java.nio.charset.StandardCharsets.UTF_8)
            + "&From=" + java.net.URLEncoder.encode(smsFromNumber, java.nio.charset.StandardCharsets.UTF_8)
            + "&Body=" + java.net.URLEncoder.encode(delivery.getTextBody(), java.nio.charset.StandardCharsets.UTF_8);
        HttpRequest request = HttpRequest.newBuilder()
            .uri(URI.create(smsApiBaseUrl + "/Accounts/" + smsAccountSid + "/Messages.json"))
            .header("Authorization", "Basic " + credentials)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form))
            .build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(
            request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() / 100 != 2) {
            throw new IllegalStateException("SMS provider HTTP " + response.statusCode());
        }
        JsonNode body = objectMapper.readTree(response.body());
        delivery.markSent(body.path("sid").asString(null));
        deliveryRepository.save(delivery);
    }

    private void deliverInApp(NotificationDelivery delivery) {
        UUID userId = jdbc.query("""
            SELECT u.id FROM auralife.users u
            JOIN auralife.customers c ON c.user_id=u.id
            JOIN auralife.notification_deliveries nd ON nd.customer_id=c.id
            WHERE nd.id=?
            """, (rs, rowNum) -> rs.getObject("id", UUID.class),
            delivery.getId()).stream().findFirst().orElse(null);
        if (userId == null) {
            delivery.markSkipped("In-app recipient account is missing.");
            deliveryRepository.save(delivery);
            return;
        }
        jdbc.update("""
            INSERT INTO auralife.notifications(user_id,category,title,body)
            VALUES (?, 'COMMUNICATION', ?, ?)
            """, userId, delivery.getSubject(), delivery.getTextBody());
        delivery.markSent("in-app:" + delivery.getId());
        deliveryRepository.save(delivery);
    }

    private String templateFor(NotificationDelivery delivery) {
        if (delivery.getEventType().startsWith("REMINDER_CUSTOM_")) {
            return reminderTemplate;
        }
        String code = communication.templateCode(delivery.getEventType(), "WHATSAPP");
        if (StringUtils.hasText(code)) {
            String providerName = communication.providerTemplateName(code, "WHATSAPP", "EN");
            if (StringUtils.hasText(providerName)) return providerName;
        }
        String fallback = switch (delivery.getEventType()) {
            case "BOOKING_RECEIVED" -> bookingTemplate;
            case "CONFIRMATION" -> confirmationTemplate;
            case "RESCHEDULED", "RESCHEDULE_REQUESTED" -> rescheduleTemplate;
            case "CANCELLATION" -> cancellationTemplate;
            case "REMINDER" -> reminderTemplate;
            case "ADMIN_NEW_BOOKING" -> adminNewTemplate;
            case "ADMIN_CANCELLATION" -> adminCancellationTemplate;
            default -> bookingTemplate;
        };
        code = switch (delivery.getEventType()) {
            case "BOOKING_RECEIVED", "CONFIRMATION" -> "BOOKING_CONFIRMATION";
            case "RESCHEDULED", "RESCHEDULE_REQUESTED" -> "RESCHEDULING";
            case "CANCELLATION", "ADMIN_CANCELLATION" -> "CANCELLATION";
            case "REMINDER", "REMINDER_2_HOURS" -> "SESSION_REMINDER";
            case "FEEDBACK_PENDING" -> "HEALING_PROGRESS_FOLLOW_UP";
            case "PAYMENT_ACKNOWLEDGED" -> "PAYMENT_ACKNOWLEDGEMENT";
            default -> "BOOKING_CONFIRMATION";
        };
        String providerName = communication.providerTemplateName(
            code, "WHATSAPP", "EN");
        return StringUtils.hasText(providerName) ? providerName : fallback;
    }

    private String emailSubject(Appointment appointment, String eventType) {
        if (eventType.startsWith("REMINDER_CUSTOM_")) {
            return "Appointment reminder — " + appointment.getBookingReference();
        }
        return switch (eventType) {
            case "CONFIRMATION" -> "Appointment confirmed — " + appointment.getBookingReference();
            case "RESCHEDULED" -> "Appointment rescheduled — " + appointment.getBookingReference();
            case "RESCHEDULE_REQUESTED" -> "Reschedule request received — " + appointment.getBookingReference();
            case "CANCELLATION" -> "Appointment cancelled — " + appointment.getBookingReference();
            case "REMINDER" -> "Appointment reminder — " + appointment.getBookingReference();
            case "SESSION_COMPLETED" -> "Your AuraLife session is complete";
            default -> "Appointment request received — " + appointment.getBookingReference();
        };
    }

    private String emailText(Appointment appointment, String eventType) {
        String schedule = scheduledTime(appointment);
        return "AuraLife\n\n"
            + eventLabel(eventType) + "\n"
            + "Booking reference: " + appointment.getBookingReference() + "\n"
            + "Program: " + appointment.getProgram().getSlug() + "\n"
            + "Session: " + appointment.getSessionType() + "\n"
            + "Preferred or scheduled time: " + schedule + "\n"
            + "Timezone: " + IndiaTime.ZONE_ID + " (IST)\n\n"
            + "This message is for complementary wellness support and is not medical care.";
    }

    private String scheduledTime(Appointment appointment) {
        OffsetDateTime value = appointment.getScheduledStartAt() != null
            ? appointment.getScheduledStartAt() : appointment.getRequestedStartAt();
        return IndiaTime.normalize(value)
            .format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'IST'"));
    }

    private String eventLabel(String eventType) {
        if (eventType.startsWith("REMINDER_CUSTOM_")) {
            return "Reminder: your AuraLife appointment is approaching.";
        }
        return switch (eventType) {
            case "CONFIRMATION" -> "Your appointment has been confirmed.";
            case "RESCHEDULED" -> "Your appointment has been rescheduled.";
            case "RESCHEDULE_REQUESTED" -> "Your rescheduling request has been received and is pending review.";
            case "CANCELLATION" -> "Your appointment has been cancelled.";
            case "REMINDER" -> "Reminder: your AuraLife appointment is approaching.";
            case "SESSION_COMPLETED" -> "Your AuraLife session is complete. Please share your feedback.";
            case "ADMIN_NEW_BOOKING" -> "A new appointment request was received.";
            case "ADMIN_CANCELLATION" -> "A customer appointment was cancelled.";
            default -> "We received your appointment request.";
        };
    }

    private String emailHtmlText(String subject, String text) {
        String escapedText = text.replace("&", "&amp;").replace("\n", "<br>");
        return """
            <!doctype html>
            <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
            <body style="margin:0;background:#f4f7f3;font-family:Arial,sans-serif;color:#18332a">
              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background:#f4f7f3;padding:24px">
                <tr><td align="center">
                  <table role="presentation" width="600" cellspacing="0" cellpadding="0" style="max-width:600px;width:100%%;background:#ffffff;border-radius:18px;overflow:hidden">
                    <tr><td style="background:#315f52;padding:28px;color:#ffffff">
                      <div style="font-size:22px;font-weight:bold">AuraLife</div>
                      <div style="font-size:13px;letter-spacing:1px;opacity:.85">HOLISTIC WELLNESS PRACTICE</div>
                    </td></tr>
                    <tr><td style="padding:32px">
                      <h1 style="font-family:Georgia,serif;font-size:26px;margin:0 0 18px">%s</h1>
                      <div style="line-height:1.7">%s</div>
                    </td></tr>
                    <tr><td style="padding:18px 32px;background:#edf3ee;font-size:12px;line-height:1.6;color:#52665d">
                      Complementary wellness support only. It does not replace diagnosis or treatment by a qualified medical professional.
                    </td></tr>
                  </table>
                </td></tr>
              </table>
            </body></html>
            """.formatted(subject, escapedText);
    }

    private List<String> splitRecipients(String value) {
        if (!StringUtils.hasText(value)) return List.of();
        return Arrays.stream(value.split(","))
            .map(recipient -> recipient.trim())
            .filter(StringUtils::hasText)
            .toList();
    }

    private Map<String, String> placeholders(Appointment appointment, String eventType) {
        OffsetDateTime value = appointment.getScheduledStartAt() != null
            ? appointment.getScheduledStartAt() : appointment.getRequestedStartAt();
        OffsetDateTime india = IndiaTime.normalize(value);
        String healerName = "AuraLife healer";
        if (appointment.getHealerId() != null) {
            String name = jdbc.query(
                "SELECT display_name FROM auralife.healers WHERE id=?",
                (rs, rowNum) -> rs.getString("display_name"),
                appointment.getHealerId()).stream().findFirst().orElse(null);
            if (StringUtils.hasText(name)) healerName = name;
        }
        Map<String, String> placeholders = new LinkedHashMap<>();
        placeholders.put("customerName", appointment.getCustomer().getFullName());
        placeholders.put("sessionDate",
            india.format(DateTimeFormatter.ofPattern("dd MMM yyyy")));
        placeholders.put("sessionTime",
            india.format(DateTimeFormatter.ofPattern("hh:mm a")));
        placeholders.put("healerName", healerName);
        placeholders.put("bookingId", appointment.getBookingReference());
        placeholders.put("sessionType", appointment.getSessionType().name());
        placeholders.put("rescheduleContact",
            StringUtils.hasText(adminEmails) ? adminEmails : "AuraLife support");
        placeholders.put("feedbackLink",
            "https://auralife.in/feedback");
        placeholders.put("announcementText", eventLabel(eventType));
        return placeholders;
    }

    private boolean customerConsent(UUID customerId, String channel) {
        Boolean consent = jdbc.queryForObject("""
            SELECT EXISTS(
              SELECT 1 FROM auralife.customer_consent_records
              WHERE customer_id=? AND channel=? AND accepted=true
                AND revoked_at IS NULL
            )
            """, Boolean.class, customerId, channel);
        return Boolean.TRUE.equals(consent);
    }

    private boolean inAppEnabled(UUID customerId) {
        Boolean enabled = jdbc.query("""
            SELECT enabled FROM auralife.communication_preferences
            WHERE customer_id=? AND channel='IN_APP'
            """, (rs, rowNum) -> rs.getBoolean("enabled"), customerId)
            .stream().findFirst().orElse(null);
        return enabled == null || enabled;
    }

    private boolean channelEnabled(String channel) {
        Boolean enabled = jdbc.query("""
            SELECT enabled FROM auralife.communication_channel_configs
            WHERE channel=?
            """, (rs, rowNum) -> rs.getBoolean("enabled"), channel)
            .stream().findFirst().orElse(null);
        return enabled == null || enabled;
    }

    private String categoryForEvent(String eventType) {
        if (eventType.startsWith("REMINDER_CUSTOM_")) return "SESSION_REMINDER";
        return switch (eventType) {
            case "CONFIRMATION", "BOOKING_RECEIVED" -> "BOOKING_CONFIRMATION";
            case "RESCHEDULED", "RESCHEDULE_REQUESTED" -> "RESCHEDULING";
            case "CANCELLATION", "ADMIN_CANCELLATION" -> "CANCELLATION";
            case "REMINDER", "REMINDER_2_HOURS" -> "SESSION_REMINDER";
            default -> eventType;
        };
    }

    @Transactional
    public void retry(UUID notificationId) {
        NotificationDelivery delivery = deliveryRepository.findById(notificationId)
            .orElseThrow(() -> new IllegalArgumentException("Notification delivery was not found."));
        if (!Set.of("FAILED", "RETRY_PENDING").contains(delivery.getStatus())) {
            throw new IllegalStateException(
                "Notification is not eligible for manual retry.");
        }
        if (!consentValid(delivery)) {
            throw new IllegalStateException(
                "Customer consent is no longer valid.");
        }
        delivery.resetForRetry();
        deliveryRepository.save(delivery);
    }

    @Transactional(readOnly = true)
    public org.springframework.data.domain.Page<NotificationDelivery> list(int page, int size) {
        return deliveryRepository.findAllByOrderByCreatedAtDesc(
            PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
    }

    @Transactional(readOnly = true)
    public NotificationDelivery get(UUID notificationId) {
        return deliveryRepository.findById(notificationId)
            .orElseThrow(() -> new IllegalArgumentException("Notification delivery was not found."));
    }
}
