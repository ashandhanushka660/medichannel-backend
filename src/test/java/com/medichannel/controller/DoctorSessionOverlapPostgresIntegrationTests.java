package com.medichannel.controller;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import com.medichannel.config.WorkHoursClockTestConfiguration;
import com.medichannel.entity.Doctor;
import com.medichannel.entity.DoctorSession;
import com.medichannel.entity.Role;
import com.medichannel.entity.Room;
import com.medichannel.entity.Specialisation;
import com.medichannel.entity.User;
import com.medichannel.enums.ConsultationType;
import com.medichannel.enums.RoomType;
import com.medichannel.repository.DoctorRepository;
import com.medichannel.repository.DoctorSessionRepository;
import com.medichannel.repository.RoleRepository;
import com.medichannel.repository.RoomRepository;
import com.medichannel.repository.SpecialisationRepository;
import com.medichannel.repository.UserRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/medichannel_test",
    "spring.datasource.username=postgres",
    "spring.datasource.password=local_test_only_password",
    "spring.datasource.driver-class-name=org.postgresql.Driver",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.show-sql=false",
    "spring.jpa.open-in-view=false",
    "spring.jpa.properties.hibernate.jdbc.time_zone=UTC"
})
@Import(WorkHoursClockTestConfiguration.class)
@AutoConfigureMockMvc
class DoctorSessionOverlapPostgresIntegrationTests {

    @Autowired private MockMvc mockMvc;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private SpecialisationRepository specialisationRepository;
    @Autowired private DoctorRepository doctorRepository;
    @Autowired private RoomRepository roomRepository;
    @Autowired private DoctorSessionRepository doctorSessionRepository;
    @Autowired private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private static RequestPostProcessor tokenFor(UUID userId, String role) {
        return jwt()
                .jwt(j -> j.subject(userId.toString()).claim("role", role))
                .authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private User createUser(String roleName, String email) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User u = new User(role, email, "hashed-password");
        u.activateAfterVerification();
        return userRepository.saveAndFlush(u);
    }

    private Doctor createDoctor(String suffix) {
        User u = createUser("DOCTOR", "ovdoc-" + suffix + "@test.local");
        Specialisation sp = specialisationRepository.saveAndFlush(
                new Specialisation("OvSpec " + suffix, "Overlap test"));
        Doctor d = new Doctor(u, sp, "Nimal", "Silva",
                "SLMC-OV-" + suffix, "MBBS", "Bio", new BigDecimal("2500.00"));
        return doctorRepository.saveAndFlush(d);
    }

    private Room createRoom(String suffix) {
        return roomRepository.saveAndFlush(
                new Room("OV-" + suffix.substring(0, Math.min(8, suffix.length())),
                        "Room " + suffix, "Floor 1", RoomType.CONSULTATION, 30));
    }

    private String sessionJson(UUID doctorId, UUID roomId, LocalDate date,
                               String start, String end, String type) {
        String roomPart = roomId == null ? "null" : "\"" + roomId + "\"";
        return "{"
                + "\"doctorId\":\"" + doctorId + "\","
                + "\"roomId\":" + roomPart + ","
                + "\"sessionDate\":\"" + date + "\","
                + "\"startTime\":\"" + start + "\","
                + "\"endTime\":\"" + end + "\","
                + "\"consultationType\":\"" + type + "\","
                + "\"maxAppointments\":10,"
                + "\"minutesPerPatient\":5,"
                + "\"feeLkr\":2500.00"
                + "}";
    }

    @Test
    @Transactional
    void crossTypeAndSameTypeAndRoomOverlapsAreRejectedWithDistinctMessages() throws Exception {
        String u = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        User manager = createUser("MANAGER", "ovmgr-" + u + "@test.local");
        User admin = createUser("ADMIN", "ovadm-" + u + "@test.local");
        User customer = createUser("CUSTOMER", "ovcust-" + u + "@test.local");
        Doctor doc1 = createDoctor("1-" + u);
        Doctor doc2 = createDoctor("2-" + u);
        Room room1 = createRoom("1-" + u);
        Room room2 = createRoom("2-" + u);
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(10);

        // RBAC: CUSTOMER and DOCTOR cannot create sessions; MANAGER and ADMIN can
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(customer.getId(), "CUSTOMER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room1.getId(), date, "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(doc1.getUser().getId(), "DOCTOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room1.getId(), date, "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isForbidden());

        // Invalid start/end ordering rejected
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room1.getId(), date, "11:00", "07:00", "PHYSICAL")))
                .andExpect(status().isBadRequest());

        // 1. Create PHYSICAL morning session for doc1 in room1
        MvcResult createdRes = mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room1.getId(), date, "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isCreated())
                .andReturn();
        String physId = createdRes.getResponse().getContentAsString()
                .replaceAll(".*\"sessionId\":\"([^\"]+)\".*", "$1");

        // PHYSICAL vs PHYSICAL same doctor -> 409 Doctor conflict
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room2.getId(), date, "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The doctor already has another session during this time."));

        // PHYSICAL vs ONLINE same doctor -> 409 Doctor conflict
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), null, date, "07:00", "11:00", "ONLINE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The doctor already has another session during this time."));

        // Different doctor in SAME room1 -> 409 Room conflict
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc2.getId(), room1.getId(), date, "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The selected room is already assigned to another session during this time."));

        // Different doctor in DIFFERENT room2 -> 201 Created
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(admin.getId(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc2.getId(), room2.getId(), date, "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isCreated());

        // Different date allowed for doc1
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), null, date.plusDays(1), "07:00", "11:00", "ONLINE")))
                .andExpect(status().isCreated());

        // ONLINE vs ONLINE and ONLINE vs PHYSICAL on date.plusDays(1)
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), null, date.plusDays(1), "07:00", "11:00", "ONLINE")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The doctor already has another session during this time."));
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room1.getId(), date.plusDays(1), "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The doctor already has another session during this time."));

        // Updating session does not conflict with itself
        mockMvc.perform(put("/api/v1/sessions/" + physId)
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room1.getId(), date, "07:00", "11:00", "PHYSICAL")))
                .andExpect(status().isOk());

        // Create evening ONLINE session for doc1 on date, then try updating morning into evening -> 409
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), null, date, "13:00", "15:00", "ONLINE")))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/v1/sessions/" + physId)
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), room1.getId(), date, "13:00", "15:00", "PHYSICAL")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("The doctor already has another session during this time."));

        // Cancel physId -> replacement session on same morning window succeeds!
        mockMvc.perform(patch("/api/v1/sessions/" + physId + "/cancel")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Doctor rescheduled\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/sessions")
                        .with(tokenFor(manager.getId(), "MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(sessionJson(doc1.getId(), null, date, "07:00", "11:00", "ONLINE")))
                .andExpect(status().isCreated());

        // Manager session management API still works
        mockMvc.perform(get("/api/v1/sessions/manage")
                        .param("from", date.toString())
                        .param("to", date.plusDays(1).toString())
                        .with(tokenFor(manager.getId(), "MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void arbitraryTimeBoundaryAndContainmentAndOneMinuteOverlapsEnforcedInPostgres() {
        String u = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Doctor doc = createDoctor("bnd-" + u);
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Colombo")).plusYears(2);

        // Existing 09:00-11:00 ONLINE
        DoctorSession base = new DoctorSession(
                doc, null, date, LocalTime.of(9, 0), LocalTime.of(11, 0),
                ConsultationType.ONLINE, 10);
        doctorSessionRepository.saveAndFlush(base);

        // Exact duplicate, contained (09:30-10:30), containing (08:30-11:30), 1-min overlap (10:59-12:00)
        for (LocalTime[] pair : List.of(
                new LocalTime[]{LocalTime.of(9, 0), LocalTime.of(11, 0)},
                new LocalTime[]{LocalTime.of(9, 30), LocalTime.of(10, 30)},
                new LocalTime[]{LocalTime.of(8, 30), LocalTime.of(11, 30)},
                new LocalTime[]{LocalTime.of(10, 59), LocalTime.of(12, 0)}
        )) {
            assertThat(doctorSessionRepository.existsOverlappingDoctorSession(
                    doc.getId(), date, pair[0], pair[1],
                    com.medichannel.enums.SessionStatus.CANCELLED, new UUID(0L, 0L))).isTrue();

            DoctorSession attempt = new DoctorSession(
                    doc, null, date, pair[0], pair[1], ConsultationType.ONLINE, 10);
            var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            assertThatThrownBy(() -> tx.executeWithoutResult(status -> doctorSessionRepository.saveAndFlush(attempt)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        // Touching boundaries allowed: 11:00-12:00 and 08:00-09:00
        DoctorSession after = new DoctorSession(
                doc, null, date, LocalTime.of(11, 0), LocalTime.of(12, 0),
                ConsultationType.ONLINE, 10);
        DoctorSession before = new DoctorSession(
                doc, null, date, LocalTime.of(8, 0), LocalTime.of(9, 0),
                ConsultationType.ONLINE, 10);
        assertThat(doctorSessionRepository.existsOverlappingDoctorSession(
                doc.getId(), date, LocalTime.of(11, 0), LocalTime.of(12, 0),
                com.medichannel.enums.SessionStatus.CANCELLED, new UUID(0L, 0L))).isFalse();
        assertThat(doctorSessionRepository.existsOverlappingDoctorSession(
                doc.getId(), date, LocalTime.of(8, 0), LocalTime.of(9, 0),
                com.medichannel.enums.SessionStatus.CANCELLED, new UUID(0L, 0L))).isFalse();
        doctorSessionRepository.saveAndFlush(after);
        doctorSessionRepository.saveAndFlush(before);
        for (DoctorSession s : List.of(base, after, before)) {
            s.cancel();
            doctorSessionRepository.saveAndFlush(s);
        }
    }

    @Test
    void concurrentOverlappingSessionCreationPersistsOnlyOne() throws Exception {
        String u = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        User manager = createUser("MANAGER", "ovconc-" + u + "@test.local");
        Doctor doc = createDoctor("conc-" + u);
        Room room = createRoom("conc-" + u);
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Colombo")).plusYears(3);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        // Thread 1: PHYSICAL, Thread 2: ONLINE — same doctor, same date, same time
        for (int i = 0; i < 2; i++) {
            final boolean physical = (i == 0);
            futures.add(pool.submit((Callable<Integer>) () -> {
                ready.countDown();
                start.await();
                String body = physical
                        ? sessionJson(doc.getId(), room.getId(), date, "07:00", "11:00", "PHYSICAL")
                        : sessionJson(doc.getId(), null, date, "07:00", "11:00", "ONLINE");
                return mockMvc.perform(post("/api/v1/sessions")
                                .with(tokenFor(manager.getId(), "MANAGER"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn().getResponse().getStatus();
            }));
        }

        ready.await();
        start.countDown();
        List<Integer> statuses = List.of(futures.get(0).get(), futures.get(1).get());
        pool.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        List<DoctorSession> created =
                doctorSessionRepository.findByDoctor_IdAndSessionDate(doc.getId(), date);
        assertThat(created).hasSize(1);
        created.get(0).cancel();
        doctorSessionRepository.saveAndFlush(created.get(0));
    }
}
