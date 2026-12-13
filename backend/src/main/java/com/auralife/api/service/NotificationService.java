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
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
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
    private final AppointmentConsentRepository consentRepository;
    private final AppointmentRepository appointmentRepository;
    private final JavaMailSender mailSender;
    private final ObjectMapper objectMapper;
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

    public NotificationService(
        NotificationDeliveryRepository deliveryRepository,
        AppointmentConsentRepository consentRepository,
        AppointmentRepository appointmentRepository,
        JavaMailSender mailSender,
        ObjectMapper objectMapper,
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
        @Value("${spring.mail.from:no-reply@auralife.com}") String mailFrom
    ) {
        this.deliveryRepository = deliveryRepository;
        this.consentRepository = consentRepository;
        this.appointmentRepository = appointmentRepository;
        this.mailSender = mailSender;
        this.objectMapper = objectMapper;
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
    }

    @Transactional
    public void enqueueAppointmentEvent(Appointment appointment, String eventType) {
        boolean emailConsent = consentRepository.existsByAppointmentIdAndConsentType(
            appointment.getId(), "EMAIL_NOTIFICATIONS");
        boolean whatsappConsent = consentRepository.existsByAppointmentIdAndConsentType(
            appointment.getId(), "WHATSAPP_NOTIFICATIONS");

        String recipientEmail = appointment.getCustomer().getGuestEmail();
        if (emailConsent && StringUtils.hasText(recipientEmail)) {
            enqueueEmail(appointment, eventType, recipientEmail.trim());
        }
        if (whatsappConsent) {
            enqueueWhatsApp(appointment, eventType, appointment.getCustomer().getPhoneE164());
        }

        if (eventType.equals("BOOKING_RECEIVED")) {
            enqueueAdmin(appointment, "ADMIN_NEW_BOOKING");
        } else if (eventType.equals("CANCELLATION")) {
            enqueueAdmin(appointment, "ADMIN_CANCELLATION");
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
        String html = emailHtml(appointment, eventType, subject);
        enqueueUnique(appointment, "EMAIL", eventType, recipient, subject, text, html,
            "email:" + eventType + ":" + appointment.getId());
    }

    private void enqueueWhatsApp(Appointment appointment, String eventType, String recipient) {
        String subject = "AuraLife " + eventType.toLowerCase().replace('_', ' ');
        String text = emailText(appointment, eventType);
        enqueueUnique(appointment, "WHATSAPP", eventType, recipient, subject, text, null,
            "whatsapp:" + eventType + ":" + appointment.getId());
    }

    private void enqueueUnique(Appointment appointment, String channel, String eventType, String recipient,
                               String subject, String text, String html, String idempotencyKey) {
        if (deliveryRepository.findByIdempotencyKey(idempotencyKey).isPresent()) return;
        deliveryRepository.save(new NotificationDelivery(
            appointment, channel, eventType, recipient, subject, text, html, idempotencyKey));
    }

    @Scheduled(fixedDelayString = "${app.notifications.retry-delay-ms:60000}")
    @Transactional
    public void processDueDeliveries() {
        for (NotificationDelivery delivery : deliveryRepository.findDueDeliveries(
            Instant.now(), PageRequest.of(0, 50))) {
            try {
                if (delivery.getChannel().equals("EMAIL")) {
                    deliverEmail(delivery);
                } else {
                    deliverWhatsApp(delivery);
                }
            } catch (Exception exception) {
                delivery.markFailure(exception.getMessage());
                deliveryRepository.save(delivery);
                log.warn("Notification delivery failed id={} channel={} event={} attempt={}",
                    delivery.getId(), delivery.getChannel(), delivery.getEventType(), delivery.getAttempts());
            }
        }
    }

    @Scheduled(cron = "${app.notifications.reminder-cron:0 15 * * * *}")
    @Transactional
    public void enqueueReminders() {
        OffsetDateTime now = OffsetDateTime.now(IndiaTime.ZONE);
        OffsetDateTime from = now.plusHours(23);
        OffsetDateTime to = now.plusHours(25);
        List<AppointmentStatus> statuses = List.of(AppointmentStatus.CONFIRMED, AppointmentStatus.RESCHEDULED);
        for (Appointment appointment : appointmentRepository.findScheduledBetween(statuses, from, to)) {
            try {
                enqueueAppointmentEvent(appointment, "REMINDER");
            } catch (Exception exception) {
                log.error("Could not enqueue reminder for appointment {}", appointment.getBookingReference(), exception);
            }
        }
        OffsetDateTime twoHourFrom = now.plusHours(1).plusMinutes(45);
        OffsetDateTime twoHourTo = now.plusHours(2).plusMinutes(15);
        for (Appointment appointment : appointmentRepository.findScheduledBetween(statuses, twoHourFrom, twoHourTo)) {
            try {
                enqueueAppointmentEvent(appointment, "REMINDER_2_HOURS");
            } catch (Exception exception) {
                log.error("Could not enqueue two-hour reminder for appointment {}", appointment.getBookingReference(), exception);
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
            throw new IllegalStateException("Meta Cloud API HTTP " + response.statusCode()
                + ": " + response.body());
        }
        JsonNode body = objectMapper.readTree(response.body());
        String providerId = body.path("messages").isArray() && body.path("messages").size() > 0
            ? body.path("messages").get(0).path("id").asString(null)
            : null;
        delivery.markSent(providerId);
        deliveryRepository.save(delivery);
    }

    private String templateFor(NotificationDelivery delivery) {
        return switch (delivery.getEventType()) {
            case "BOOKING_RECEIVED" -> bookingTemplate;
            case "CONFIRMATION" -> confirmationTemplate;
            case "RESCHEDULED" -> rescheduleTemplate;
            case "CANCELLATION" -> cancellationTemplate;
            case "REMINDER" -> reminderTemplate;
            case "ADMIN_NEW_BOOKING" -> adminNewTemplate;
            case "ADMIN_CANCELLATION" -> adminCancellationTemplate;
            default -> bookingTemplate;
        };
    }

    private String emailSubject(Appointment appointment, String eventType) {
        return switch (eventType) {
            case "CONFIRMATION" -> "Appointment confirmed — " + appointment.getBookingReference();
            case "RESCHEDULED" -> "Appointment rescheduled — " + appointment.getBookingReference();
            case "CANCELLATION" -> "Appointment cancelled — " + appointment.getBookingReference();
            case "REMINDER" -> "Appointment reminder — " + appointment.getBookingReference();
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
        return switch (eventType) {
            case "CONFIRMATION" -> "Your appointment has been confirmed.";
            case "RESCHEDULED" -> "Your appointment has been rescheduled.";
            case "CANCELLATION" -> "Your appointment has been cancelled.";
            case "REMINDER" -> "Reminder: your AuraLife appointment is approaching.";
            case "ADMIN_NEW_BOOKING" -> "A new appointment request was received.";
            case "ADMIN_CANCELLATION" -> "A customer appointment was cancelled.";
            default -> "We received your appointment request.";
        };
    }

    private String emailHtml(Appointment appointment, String eventType, String subject) {
        String text = emailText(appointment, eventType).replace("&", "&amp;").replace("\n", "<br>");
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
            """.formatted(subject, text);
    }

    private List<String> splitRecipients(String value) {
        if (!StringUtils.hasText(value)) return List.of();
        return Arrays.stream(value.split(","))
            .map(recipient -> recipient.trim())
            .filter(StringUtils::hasText)
            .toList();
    }

    @Transactional
    public void retry(UUID notificationId) {
        NotificationDelivery delivery = deliveryRepository.findById(notificationId)
            .orElseThrow(() -> new IllegalArgumentException("Notification delivery was not found."));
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
