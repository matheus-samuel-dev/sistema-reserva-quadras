package com.playspace.api.report;

import com.playspace.api.modality.SportModalityService;
import com.playspace.api.payment.Payment;
import com.playspace.api.payment.PaymentRepository;
import com.playspace.api.payment.PaymentStatus;
import com.playspace.api.reservation.Reservation;
import com.playspace.api.reservation.ReservationRepository;
import com.playspace.api.reservation.ReservationStatus;
import com.playspace.api.security.CurrentUserService;
import com.playspace.api.settings.BusinessTimeService;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai")
public class AssistantController {
    private final CurrentUserService currentUser;
    private final ReservationRepository reservations;
    private final PaymentRepository payments;
    private final SportModalityService modalities;
    private final BusinessTimeService businessTime;

    public AssistantController(
            CurrentUserService currentUser,
            ReservationRepository reservations,
            PaymentRepository payments,
            SportModalityService modalities,
            BusinessTimeService businessTime
    ) {
        this.currentUser = currentUser;
        this.reservations = reservations;
        this.payments = payments;
        this.modalities = modalities;
        this.businessTime = businessTime;
    }

    @PostMapping("/ask")
    Map<String, String> ask(@RequestBody Map<String, String> payload) {
        var user = currentUser.user();
        var question = normalize(payload.getOrDefault("question", ""));
        var myReservations = reservations.findByClientIdOrderByDateDescStartTimeDesc(user.getId());
        var played = myReservations.stream()
                .filter(item -> item.getStatus() == ReservationStatus.CONCLUIDA)
                .toList();
        var favoriteCode = mostFrequent(played.stream().map(Reservation::getModality).toList());
        var favoriteModality = favoriteCode == null ? "ainda não identificada" : modalities.displayName(favoriteCode);
        var hours = played.stream().mapToLong(item -> Duration.between(item.getStartTime(), item.getEndTime()).toMinutes()).sum() / 60.0;
        var attendanceBase = myReservations.stream().filter(item ->
                item.getStatus() == ReservationStatus.CONCLUIDA || item.getStatus() == ReservationStatus.CANCELADA).count();
        var attendance = attendanceBase == 0 ? 0 : Math.round(played.size() * 100.0 / attendanceBase);
        var answer = "Com base no seu histórico, sua modalidade mais praticada é " + favoriteModality
                + ", com " + String.format(Locale.forLanguageTag("pt-BR"), "%.1f", hours)
                + " hora(s) concluída(s) e " + attendance + "% de comparecimento.";

        if (question.contains("gastei") || question.contains("gasto")) {
            var approved = payments.findByReservationClientIdOrderByCreatedAtDesc(user.getId()).stream()
                    .filter(item -> item.getStatus() == PaymentStatus.APROVADO && item.getPaidAt() != null)
                    .toList();
            var today = businessTime.today();
            var monthStart = today.withDayOfMonth(1);
            var yearStart = today.withDayOfYear(1);
            var month = sumFrom(approved, monthStart);
            var year = sumFrom(approved, yearStart);
            answer = "Seus pagamentos aprovados somam " + currency(month) + " neste mês e " + currency(year) + " neste ano.";
        } else if (question.contains("ultima")) {
            var now = businessTime.now();
            var last = myReservations.stream()
                    .filter(item -> item.getStatus() != ReservationStatus.CANCELADA)
                    .filter(item -> !LocalDateTime.of(item.getDate(), item.getEndTime()).isAfter(now))
                    .max(Comparator.comparing(Reservation::getDate).thenComparing(Reservation::getEndTime));
            answer = last.map(item -> "Sua última reserva realizada foi " + item.getCode() + " na "
                            + item.getCourt().getName() + ", em " + item.getDate() + ".")
                    .orElse("Você ainda não possui uma reserva realizada no histórico.");
        } else if (question.contains("horario")) {
            var bestTime = mostFrequent(played.stream()
                    .map(item -> String.format("%02d:%02d", item.getStartTime().getHour(), item.getStartTime().getMinute()))
                    .toList());
            answer = bestTime == null
                    ? "Você ainda não possui partidas concluídas suficientes para identificar um horário favorito."
                    : "O início mais frequente das suas partidas concluídas é às " + bestTime + ".";
        } else if (question.contains("quadra")) {
            var courtId = played.stream().collect(Collectors.groupingBy(
                            item -> item.getCourt().getId(), Collectors.counting()))
                    .entrySet().stream().sorted(Map.Entry.<Long, Long>comparingByValue().reversed()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .map(Map.Entry::getKey).findFirst();
            var representative = courtId.flatMap(id -> played.stream()
                    .filter(item -> item.getCourt().getId().equals(id)).findFirst());
            answer = representative
                    .map(item -> "A quadra que você mais utilizou em partidas concluídas é a " + item.getCourt().getName()
                            + ", principalmente para " + modalities.displayName(item.getModality()) + ".")
                    .orElse("Você ainda não possui partidas concluídas suficientes para identificar uma quadra favorita.");
        }
        return Map.of("assistant", "PlaySpace Assistente", "answer", answer);
    }

    private BigDecimal sumFrom(List<Payment> approved, java.time.LocalDate start) {
        var zone = businessTime.zoneId();
        return approved.stream()
                .filter(item -> !item.getPaidAt().atZoneSameInstant(zone).toLocalDate().isBefore(start))
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String mostFrequent(List<String> values) {
        return values.stream().filter(value -> value != null && !value.isBlank())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).findFirst().orElse(null);
    }

    private String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
    }

    private String currency(BigDecimal value) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(value);
    }
}
