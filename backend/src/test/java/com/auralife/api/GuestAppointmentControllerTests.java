// package com.auralife.api;

// import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
// import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
// import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// import com.auralife.api.entity.Program;
// import com.auralife.api.entity.SessionType;
// import com.auralife.api.repository.AppointmentConsentRepository;
// import com.auralife.api.repository.AppointmentRepository;
// import com.auralife.api.repository.AppointmentStatusHistoryRepository;
// import com.auralife.api.repository.CustomerAddressRepository;
// import com.auralife.api.repository.CustomerRepository;
// import com.auralife.api.repository.ProgramRepository;
// import java.util.UUID;
// import org.junit.jupiter.api.BeforeEach;
// import org.junit.jupiter.api.Test;
// import org.springframework.beans.factory.annotation.Autowired;
// import org.springframework.boot.test.context.SpringBootTest;
// import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
// import org.springframework.http.MediaType;
// import org.springframework.test.context.ActiveProfiles;
// import org.springframework.test.web.servlet.MockMvc;

// @SpringBootTest
// @AutoConfigureMockMvc
// @ActiveProfiles("test")
// class GuestAppointmentControllerTests {
//     @Autowired
//     private MockMvc mockMvc;

//     @Autowired
//     private ProgramRepository programRepository;

//     @Autowired
//     private AppointmentRepository appointmentRepository;

//     @Autowired
//     private AppointmentStatusHistoryRepository historyRepository;

//     @Autowired
//     private AppointmentConsentRepository consentRepository;

//     @Autowired
//     private CustomerAddressRepository addressRepository;

//     @Autowired
//     private CustomerRepository customerRepository;

//     @BeforeEach
//     void setUp() {
//         consentRepository.deleteAll();
//         historyRepository.deleteAll();
//         appointmentRepository.deleteAll();
//         addressRepository.deleteAll();
//         customerRepository.deleteAll();
//         programRepository.deleteAll();

//         Program program = new Program("wellness-support");
//         program.setActive(true);
//         program.setPublished(true);
//         program.getSessionTypes().add(SessionType.ONLINE);
//         program.setSessionDurationMinutes((short) 45);
//         programRepository.saveAndFlush(program);
//     }

//     @Test
//     void guestRequestIsPendingAndDuplicateSubmissionIsIdempotent() throws Exception {
//         String idempotencyKey = UUID.randomUUID().toString();
//         String payload = """
//             {
//               "fullName": "Test Client",
//               "phoneE164": "+14155552671",
//               "email": "client@example.test",
//               "city": "Example City",
//               "country": "Example Country",
//               "programSlug": "wellness-support",
//               "requestedStartAt": "2099-01-15T10:00:00-05:00",
//               "timezone": "America/New_York",
//               "sessionType": "ONLINE",
//               "privacyConsentAccepted": true,
//               "wellnessDisclaimerAccepted": true
//             }
//             """;

//         mockMvc.perform(post("/api/v1/appointments")
//                 .header("Idempotency-Key", idempotencyKey)
//                 .contentType(MediaType.APPLICATION_JSON)
//                 .content(payload))
//             .andExpect(status().isCreated())
//             .andExpect(jsonPath("$.status").value("PENDING"))
//             .andExpect(jsonPath("$.bookingReference").isNotEmpty())
//             .andExpect(jsonPath("$.message").value("Request received. It is pending and is not a confirmed appointment."));

//         mockMvc.perform(post("/api/v1/appointments")
//                 .header("Idempotency-Key", idempotencyKey)
//                 .contentType(MediaType.APPLICATION_JSON)
//                 .content(payload))
//             .andExpect(status().isCreated())
//             .andExpect(jsonPath("$.status").value("PENDING"));

//         org.junit.jupiter.api.Assertions.assertEquals(1, appointmentRepository.count());
//         org.junit.jupiter.api.Assertions.assertEquals(2, consentRepository.count());
//     }

//     @Test
//     void reusingIdempotencyKeyWithDifferentRequestReturnsConflict() throws Exception {
//         String idempotencyKey = UUID.randomUUID().toString();
//         String payload = """
//             {
//               "fullName": "First Client",
//               "phoneE164": "+14155552671",
//               "programSlug": "wellness-support",
//               "requestedStartAt": "2099-01-15T10:00:00-05:00",
//               "timezone": "America/New_York",
//               "sessionType": "ONLINE",
//               "privacyConsentAccepted": true,
//               "wellnessDisclaimerAccepted": true
//             }
//             """;
//         String changedPayload = payload.replace("First Client", "Different Client");

//         mockMvc.perform(post("/api/v1/appointments")
//                 .header("Idempotency-Key", idempotencyKey)
//                 .contentType(MediaType.APPLICATION_JSON)
//                 .content(payload))
//             .andExpect(status().isCreated());

//         mockMvc.perform(post("/api/v1/appointments")
//                 .header("Idempotency-Key", idempotencyKey)
//                 .contentType(MediaType.APPLICATION_JSON)
//                 .content(changedPayload))
//             .andExpect(status().isConflict())
//             .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
//     }

//     @Test
//     void bookingWithoutWellnessConsentIsRejected() throws Exception {
//         String payload = """
//             {
//               "fullName": "Test Client",
//               "phoneE164": "+14155552671",
//               "programSlug": "wellness-support",
//               "requestedStartAt": "2099-01-15T10:00:00-05:00",
//               "timezone": "America/New_York",
//               "sessionType": "ONLINE",
//               "privacyConsentAccepted": true,
//               "wellnessDisclaimerAccepted": false
//             }
//             """;

//         mockMvc.perform(post("/api/v1/appointments")
//                 .header("Idempotency-Key", UUID.randomUUID().toString())
//                 .contentType(MediaType.APPLICATION_JSON)
//                 .content(payload))
//             .andExpect(status().isBadRequest())
//             .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

//         org.junit.jupiter.api.Assertions.assertEquals(0, appointmentRepository.count());
//     }
// }
