package com.playspace.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.playspace.api.common.BusinessException;
import com.playspace.api.common.ConflictException;
import com.playspace.api.court.CourtRepository;
import com.playspace.api.court.CourtStatus;
import com.playspace.api.payment.Payment;
import com.playspace.api.payment.PaymentMethod;
import com.playspace.api.payment.PaymentRepository;
import com.playspace.api.payment.PaymentRequest;
import com.playspace.api.payment.PaymentService;
import com.playspace.api.payment.PaymentStatus;
import com.playspace.api.report.AnalyticsService;
import com.playspace.api.reservation.Reservation;
import com.playspace.api.reservation.ReservationRepository;
import com.playspace.api.reservation.ReservationRequest;
import com.playspace.api.reservation.ReservationService;
import com.playspace.api.reservation.ReservationStatus;
import com.playspace.api.security.JwtService;
import com.playspace.api.settings.BusinessTimeService;
import com.playspace.api.settings.PlatformSettingsRepository;
import com.playspace.api.user.PasswordPolicy;
import com.playspace.api.user.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BackendHardeningIntegrationTest {
    private static final String TEST_JWT_SECRET = "playspace-test-secret-key-with-at-least-256-bits-demo";

    @Autowired ReservationService reservationService;
    @Autowired PaymentService paymentService;
    @Autowired ReservationRepository reservations;
    @Autowired PaymentRepository payments;
    @Autowired CourtRepository courts;
    @Autowired UserRepository users;
    @Autowired PlatformSettingsRepository settings;
    @Autowired PasswordPolicy passwordPolicy;
    @Autowired JwtService jwtService;
    @Autowired AnalyticsService analytics;
    @Autowired BusinessTimeService businessTime;
    @Autowired MockMvc mvc;

    @Test
    @WithUserDetails("cliente@playspace.com")
    void exposesOnlyOperationalSettingsToAuthenticatedClients() throws Exception {
        mvc.perform(get("/api/settings/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("PlaySpace"))
                .andExpect(jsonPath("$.openingTime").isString())
                .andExpect(jsonPath("$.modalities").isArray())
                .andExpect(jsonPath("$.acceptPix").isBoolean())
                .andExpect(jsonPath("$.document").doesNotExist())
                .andExpect(jsonPath("$.pixKey").doesNotExist())
                .andExpect(jsonPath("$.minimumPasswordLength").doesNotExist())
                .andExpect(jsonPath("$.sessionMinutes").doesNotExist());

        mvc.perform(get("/api/settings"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("admin@playspace.com")
    void listsAdministrativeResourcesWithoutOptionalTextFilters() throws Exception {
        mvc.perform(get("/api/championships")).andExpect(status().isOk());
        mvc.perform(get("/api/reservations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].client.password").doesNotExist())
                .andExpect(jsonPath("$[0].court.hibernateLazyInitializer").doesNotExist());
        mvc.perform(get("/api/reservations")
                        .param("date", businessTime.today().toString())
                        .param("courtId", availableCourt().getId().toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reservation.client").doesNotExist());
        mvc.perform(get("/api/users/search")).andExpect(status().isOk());
    }

    @Test
    @WithUserDetails("cliente@playspace.com")
    void searchesPartnersWithoutOptionalTextFilters() throws Exception {
        mvc.perform(get("/api/partners")).andExpect(status().isOk());
    }

    @Test
    @WithUserDetails("cliente@playspace.com")
    void editsOwnPendingReservationThroughApiAndRecalculatesPrice() throws Exception {
        var client = users.findByEmail("cliente@playspace.com").orElseThrow();
        var court = availableCourt();
        var date = futureDate(82);
        var reservation = reservationService.create(request(court.getId(), date, 9, 10), client);

        var pendingPayment = new Payment();
        pendingPayment.setReservation(reservation);
        pendingPayment.setMethod(PaymentMethod.PIX);
        pendingPayment.setStatus(PaymentStatus.PENDENTE);
        pendingPayment.setAmount(reservation.getTotalValue());
        pendingPayment.setTransactionCode("PAY-EDIT-PENDING");
        payments.save(pendingPayment);

        mvc.perform(put("/api/reservations/{id}", reservation.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "courtId": %d,
                                  "date": "%s",
                                  "startTime": "09:00:00",
                                  "endTime": "11:00:00",
                                  "players": 2,
                                  "paymentMethod": "CARTAO_CREDITO",
                                  "notes": "Reserva editada pelo contrato HTTP"
                                }
                                """.formatted(court.getId(), date)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservation.getId()))
                .andExpect(jsonPath("$.endTime").value("11:00:00"))
                .andExpect(jsonPath("$.totalValue").value(
                        court.getPricePerHour().multiply(BigDecimal.valueOf(2)).doubleValue()));

        var updatedPayment = payments.findById(pendingPayment.getId()).orElseThrow();
        assertThat(updatedPayment.getAmount()).isEqualByComparingTo(court.getPricePerHour().multiply(BigDecimal.valueOf(2)));
        assertThat(updatedPayment.getMethod()).isEqualTo(PaymentMethod.CARTAO_CREDITO);
    }

    @Test
    void editEnforcesOwnershipAndDetectsAnotherReservationButNotItself() {
        var client = users.findByEmail("cliente@playspace.com").orElseThrow();
        var other = users.findByEmail("lucas@playspace.com").orElseThrow();
        var court = availableCourt();
        var date = futureDate(83);
        var first = reservationService.create(request(court.getId(), date, 12, 13), client);

        assertThat(reservationService.update(first.getId(), request(court.getId(), date, 12, 14), client).getEndTime())
                .isEqualTo(LocalTime.of(14, 0));
        assertThatThrownBy(() -> reservationService.update(first.getId(), request(court.getId(), date, 12, 13), other))
                .isInstanceOf(AccessDeniedException.class);

        reservationService.create(request(court.getId(), date, 15, 16), other);
        assertThatThrownBy(() -> reservationService.update(first.getId(), request(court.getId(), date, 15, 16), client))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Já existe uma reserva");
    }

    @Test
    void rejectsEarlyCompletionCanceledReactivationAndPastPayment() {
        var client = users.findByEmail("cliente@playspace.com").orElseThrow();
        var admin = users.findByEmail("admin@playspace.com").orElseThrow();
        var court = availableCourt();
        var date = futureDate(84);
        var confirmed = reservationService.create(request(court.getId(), date, 17, 18), client);
        assertThatThrownBy(() -> paymentService.processDemo(
                new PaymentRequest(confirmed.getId(), PaymentMethod.PIX, false), client))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Confirme a simulação");
        paymentService.processDemo(new PaymentRequest(confirmed.getId(), PaymentMethod.PIX, true), client);

        assertThatThrownBy(() -> reservationService.updateStatus(confirmed.getId(), ReservationStatus.CONCLUIDA, admin))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("após o horário final");

        var canceled = reservationService.create(request(court.getId(), futureDate(85), 19, 20), client);
        reservationService.cancel(canceled.getId(), client);
        assertThatThrownBy(() -> reservationService.updateStatus(canceled.getId(), ReservationStatus.PENDENTE, admin))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Transição de status inválida");

        var past = directReservation(client, court, businessTime.today().minusDays(1));
        assertThatThrownBy(() -> paymentService.processDemo(new PaymentRequest(past.getId(), PaymentMethod.PIX, true), client))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("horário já começou");
    }

    @Test
    void passwordPolicyUsesPersistedMinimumAndStrengthSetting() {
        var configuration = settings.findFirstByOrderByIdAsc().orElseThrow();
        configuration.setMinimumPasswordLength(12);
        configuration.setRequireStrongPassword(false);
        settings.saveAndFlush(configuration);

        passwordPolicy.validate("abcdefghijkl");
        assertThatThrownBy(() -> passwordPolicy.validate("abcdefghijk"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("12 caracteres");

        configuration.setRequireStrongPassword(true);
        settings.saveAndFlush(configuration);
        assertThatThrownBy(() -> passwordPolicy.validate("abcdefghijkl"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("letra maiúscula");
        passwordPolicy.validate("SenhaSegura@12");
    }

    @Test
    void jwtExpirationUsesPersistedSessionMinutes() {
        var configuration = settings.findFirstByOrderByIdAsc().orElseThrow();
        configuration.setSessionMinutes(37);
        settings.saveAndFlush(configuration);
        var user = users.findByEmail("cliente@playspace.com").orElseThrow();

        var token = jwtService.generate(user);
        var key = Keys.hmacShaKeyFor(TEST_JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();

        assertThat(Duration.between(claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant()))
                .isEqualTo(Duration.ofMinutes(37));
    }

    @Test
    void analyticsRevenueCountsOnlyApprovedPaymentsInRequestedPeriod() {
        var client = users.findByEmail("cliente@playspace.com").orElseThrow();
        var court = availableCourt();
        var reservation = reservationService.create(request(court.getId(), futureDate(86), 7, 8), client);
        var today = businessTime.today();
        var before = (BigDecimal) analytics.report(today, today).get("receitaTotal");
        var approved = paymentService.processDemo(new PaymentRequest(reservation.getId(), PaymentMethod.PIX, true), client);

        var pending = new Payment();
        pending.setReservation(reservation);
        pending.setMethod(PaymentMethod.PIX);
        pending.setStatus(PaymentStatus.PENDENTE);
        pending.setAmount(new BigDecimal("99999.99"));
        pending.setTransactionCode("PAY-NOT-REVENUE");
        payments.saveAndFlush(pending);

        var after = (BigDecimal) analytics.report(today, today).get("receitaTotal");
        assertThat(after.subtract(before)).isEqualByComparingTo(approved.getAmount());
    }

    @Test
    @WithUserDetails("admin@playspace.com")
    void preventsMakingCourtUnavailableWhileItHasFutureReservations() throws Exception {
        var client = users.findByEmail("cliente@playspace.com").orElseThrow();
        var court = availableCourt();
        reservationService.create(request(court.getId(), futureDate(87), 20, 21), client);

        mvc.perform(put("/api/courts/{id}", court.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "%s",
                                  "modality": "%s",
                                  "description": "Quadra em manutenção controlada.",
                                  "pricePerHour": %s,
                                  "playerCapacity": %d,
                                  "status": "EM_MANUTENCAO",
                                  "location": "%s",
                                  "lighting": %s,
                                  "covered": %s,
                                  "rating": %s
                                }
                                """.formatted(court.getName(), court.getModality(), court.getPricePerHour(),
                                court.getPlayerCapacity(), court.getLocation(), court.isLighting(), court.isCovered(),
                                court.getRating())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.details[0]").value(
                        org.hamcrest.Matchers.containsString("reservas futuras ativas")));
    }

    private ReservationRequest request(Long courtId, LocalDate date, int startHour, int endHour) {
        return new ReservationRequest(null, courtId, date, LocalTime.of(startHour, 0), LocalTime.of(endHour, 0),
                2, PaymentMethod.PIX, "Teste de endurecimento do backend");
    }

    private Reservation directReservation(com.playspace.api.user.AppUser client, com.playspace.api.court.Court court,
                                          LocalDate date) {
        var reservation = new Reservation();
        reservation.setCode("PS-PAST-PAYMENT");
        reservation.setClient(client);
        reservation.setCourt(court);
        reservation.setModality(court.getModality());
        reservation.setDate(date);
        reservation.setStartTime(LocalTime.of(10, 0));
        reservation.setEndTime(LocalTime.of(11, 0));
        reservation.setPlayers(2);
        reservation.setTotalValue(court.getPricePerHour());
        reservation.setStatus(ReservationStatus.PENDENTE);
        reservation.setPaymentMethod(PaymentMethod.PIX);
        reservation.setHistory("Reserva passada criada para teste.");
        return reservations.saveAndFlush(reservation);
    }

    private com.playspace.api.court.Court availableCourt() {
        return courts.findByStatus(CourtStatus.DISPONIVEL).get(0);
    }

    private LocalDate futureDate(int preferredOffset) {
        var maximum = settings.findFirstByOrderByIdAsc().orElseThrow().getMaximumAdvanceDays();
        return businessTime.today().plusDays(Math.min(preferredOffset, maximum));
    }
}
