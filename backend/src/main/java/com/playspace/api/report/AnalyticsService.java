package com.playspace.api.report;

import com.playspace.api.championship.ChampionshipEvent;
import com.playspace.api.championship.ChampionshipRepository;
import com.playspace.api.common.ActivityLogRepository;
import com.playspace.api.common.BusinessException;
import com.playspace.api.community.CommunityPost;
import com.playspace.api.community.CommunityPostRepository;
import com.playspace.api.community.ReviewRepository;
import com.playspace.api.court.Court;
import com.playspace.api.court.CourtRepository;
import com.playspace.api.court.CourtStatus;
import com.playspace.api.modality.SportModalityService;
import com.playspace.api.payment.Payment;
import com.playspace.api.payment.PaymentRepository;
import com.playspace.api.payment.PaymentStatus;
import com.playspace.api.reservation.Reservation;
import com.playspace.api.reservation.ReservationRepository;
import com.playspace.api.reservation.ReservationStatus;
import com.playspace.api.settings.BusinessTimeService;
import com.playspace.api.settings.PlatformSettings;
import com.playspace.api.settings.PlatformSettingsRepository;
import com.playspace.api.user.AppUser;
import com.playspace.api.user.UserResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {
    private static final Set<ReservationStatus> EFFECTIVE_STATUSES = EnumSet.of(
            ReservationStatus.CONFIRMADA, ReservationStatus.EM_ANDAMENTO, ReservationStatus.CONCLUIDA);
    private static final Set<ReservationStatus> UPCOMING_STATUSES = EnumSet.of(
            ReservationStatus.PENDENTE, ReservationStatus.CONFIRMADA, ReservationStatus.EM_ANDAMENTO);

    private final ReservationRepository reservations;
    private final PaymentRepository payments;
    private final CourtRepository courts;
    private final ActivityLogRepository activities;
    private final ReviewRepository reviews;
    private final ChampionshipRepository championships;
    private final CommunityPostRepository posts;
    private final PlatformSettingsRepository settings;
    private final SportModalityService modalities;
    private final BusinessTimeService businessTime;

    public AnalyticsService(
            ReservationRepository reservations,
            PaymentRepository payments,
            CourtRepository courts,
            ActivityLogRepository activities,
            ReviewRepository reviews,
            ChampionshipRepository championships,
            CommunityPostRepository posts,
            PlatformSettingsRepository settings,
            SportModalityService modalities,
            BusinessTimeService businessTime
    ) {
        this.reservations = reservations;
        this.payments = payments;
        this.courts = courts;
        this.activities = activities;
        this.reviews = reviews;
        this.championships = championships;
        this.posts = posts;
        this.settings = settings;
        this.modalities = modalities;
        this.businessTime = businessTime;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> adminDashboard() {
        var today = businessTime.today();
        var now = businessTime.now();
        var monthStart = today.withDayOfMonth(1);
        var monthEnd = today.withDayOfMonth(today.lengthOfMonth());
        var weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var weekEnd = weekStart.plusDays(6);
        var todayReservations = reservations.findByDateBetweenOrderByDateAscStartTimeAsc(today, today);
        var monthReservations = reservations.findByDateBetweenOrderByDateAscStartTimeAsc(monthStart, monthEnd);
        var weekReservations = reservations.findByDateBetweenOrderByDateAscStartTimeAsc(weekStart, weekEnd);
        var upcoming = reservations.findByDateBetweenOrderByDateAscStartTimeAsc(today, today.plusDays(7)).stream()
                .filter(item -> UPCOMING_STATUSES.contains(item.getStatus()))
                .filter(item -> LocalDateTime.of(item.getDate(), item.getEndTime()).isAfter(now))
                .toList();
        var approvedThisMonth = approvedPaymentsPaidBetween(monthStart, monthEnd);
        var approvedForWeek = approvedPaymentsPaidBetween(weekStart, weekEnd);

        var cards = new LinkedHashMap<String, Object>();
        cards.put("reservasHoje", todayReservations.stream().filter(item -> item.getStatus() != ReservationStatus.CANCELADA).count());
        cards.put("reservasSemana", weekReservations.stream().filter(item -> item.getStatus() != ReservationStatus.CANCELADA).count());
        cards.put("proximasReservas", upcoming.size());
        cards.put("receitaMes", sumPayments(approvedThisMonth));
        cards.put("taxaOcupacao", occupancy(monthReservations, monthStart, monthEnd, operableCourts()));
        cards.put("pagamentosPendentes", payments.countByStatus(PaymentStatus.PENDENTE));
        cards.put("cancelamentos", monthReservations.stream().filter(item -> item.getStatus() == ReservationStatus.CANCELADA).count());
        cards.put("quadraMaisReservada", mostFrequent(monthReservations.stream()
                .filter(this::effective).map(item -> item.getCourt().getName()).toList(), "Sem dados"));
        cards.put("horarioMovimento", mostFrequent(monthReservations.stream()
                .filter(this::effective).map(item -> display(item.getStartTime())).toList(), "Sem dados"));
        cards.put("receitaAprovadaSemana", sumPayments(approvedForWeek));
        cards.put("modalidadeAlta", leadingModality(monthReservations));
        cards.put("jogadoresAtivosHoje", todayReservations.stream().filter(this::effective)
                .map(item -> item.getClient().getId()).distinct().count());
        cards.put("mediaAvaliacoes", round(reviews.globalAverage()));

        var result = new LinkedHashMap<String, Object>();
        result.put("cards", cards);
        result.put("upcoming", upcoming.stream().limit(12).toList());
        result.put("activity", activities.findTop12ByOrderByCreatedAtDesc());
        result.put("weekReservations", weekReservations);
        result.put("championships", championships.findTop12ByOrderByStartDateAsc().stream()
                .map(this::championshipSummary).toList());
        result.put("communityHighlights", posts.findTop20ByOrderByCreatedAtDesc().stream().limit(5)
                .map(this::postSummary).toList());
        result.put("system", Map.of("api", "Operacional", "database", "Operacional"));
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> clientDashboard(AppUser user) {
        var today = businessTime.today();
        var myReservations = reservations.findByClientIdOrderByDateDescStartTimeDesc(user.getId());
        var completed = myReservations.stream().filter(item -> item.getStatus() == ReservationStatus.CONCLUIDA).toList();
        var consideredAttendance = myReservations.stream()
                .filter(item -> item.getStatus() == ReservationStatus.CONCLUIDA || item.getStatus() == ReservationStatus.CANCELADA)
                .toList();
        var monthStart = today.withDayOfMonth(1);
        var yearStart = today.withDayOfYear(1);
        var clientApproved = payments.findByReservationClientIdOrderByCreatedAtDesc(user.getId()).stream()
                .filter(item -> item.getStatus() == PaymentStatus.APROVADO && item.getPaidAt() != null).toList();

        var stats = new LinkedHashMap<String, Object>();
        stats.put("totalReservas", myReservations.size());
        stats.put("totalPartidas", completed.size());
        stats.put("horasJogadas", round(completed.stream().mapToLong(this::minutes).sum() / 60.0));
        stats.put("modalidadeFavorita", mostFrequent(completed.stream().map(Reservation::getModality).toList(), null));
        stats.put("horarioFavorito", mostFrequent(completed.stream().map(item -> display(item.getStartTime())).toList(), "Sem dados"));
        stats.put("diaFavorito", mostFrequent(completed.stream().map(item -> dayName(item.getDate().getDayOfWeek())).toList(), "Sem dados"));
        stats.put("gastoMensal", sumPayments(clientApproved.stream()
                .filter(item -> !item.getPaidAt().toLocalDate().isBefore(monthStart)).toList()));
        stats.put("gastoAnual", sumPayments(clientApproved.stream()
                .filter(item -> !item.getPaidAt().toLocalDate().isBefore(yearStart)).toList()));
        stats.put("frequenciaSemanal", weeklyFrequency(completed, today));
        stats.put("sequenciaAtual", currentWeeklyStreak(completed, today));
        stats.put("comparecimento", consideredAttendance.isEmpty() ? 0.0
                : round(completed.size() * 100.0 / consideredAttendance.size()));

        var recommendations = new ArrayList<String>();
        var next = myReservations.stream()
                .filter(item -> UPCOMING_STATUSES.contains(item.getStatus()))
                .filter(item -> LocalDateTime.of(item.getDate(), item.getEndTime()).isAfter(businessTime.now()))
                .min(Comparator.comparing(Reservation::getDate).thenComparing(Reservation::getStartTime));
        next.ifPresent(item -> recommendations.add("Próxima reserva: " + item.getCourt().getName() + " em "
                + item.getDate() + " às " + display(item.getStartTime()) + "."));
        var favorite = (String) stats.get("modalidadeFavorita");
        if (favorite != null) {
            recommendations.add(modalities.displayName(favorite) + " é sua modalidade mais praticada no histórico concluído.");
        }
        if (recommendations.isEmpty()) {
            recommendations.add("Você ainda não possui histórico suficiente para recomendações personalizadas.");
        }

        var result = new LinkedHashMap<String, Object>();
        result.put("profile", UserResponse.from(user));
        result.put("reservations", myReservations);
        result.put("stats", stats);
        result.put("recommendations", recommendations);
        return result;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> report(LocalDate requestedStart, LocalDate requestedEnd) {
        var today = businessTime.today();
        var start = requestedStart == null ? today.withDayOfMonth(1) : requestedStart;
        var end = requestedEnd == null ? today.withDayOfMonth(today.lengthOfMonth()) : requestedEnd;
        validatePeriod(start, end);
        var periodReservations = reservations.findByDateBetweenOrderByDateAscStartTimeAsc(start, end);
        var approved = approvedPaymentsPaidBetween(start, end);
        var report = new LinkedHashMap<String, Object>();
        report.put("receitaPorMes", revenueByMonth(approved));
        report.put("receitaTotal", sumPayments(approved));
        report.put("ocupacaoPorQuadra", occupancyByCourt(periodReservations, start, end));
        report.put("ocupacaoGeral", occupancy(periodReservations, start, end, operableCourts()));
        report.put("reservasPorModalidade", reservationsByModality(periodReservations));
        report.put("reservasPorStatus", reservationsByStatus(periodReservations));
        report.put("horariosPico", topValues(periodReservations.stream().filter(this::effective)
                .map(item -> display(item.getStartTime())).toList(), 3));
        report.put("cancelamentos", periodReservations.stream()
                .filter(item -> item.getStatus() == ReservationStatus.CANCELADA).count());
        report.put("clientesMaisAtivos", topClients(periodReservations));
        report.put("pagamentosAprovados", approved.size());
        report.put("reservasTotal", periodReservations.size());
        report.put("periodo", start + " a " + end);
        report.put("inicio", start);
        report.put("fim", end);
        return report;
    }

    private List<Payment> approvedPaymentsPaidBetween(LocalDate start, LocalDate end) {
        var zone = businessTime.zoneId();
        var from = start.atStartOfDay(zone).toOffsetDateTime();
        var endExclusive = end.plusDays(1).atStartOfDay(zone).toOffsetDateTime();
        return payments.findByStatusAndPaidAtGreaterThanEqualAndPaidAtLessThanOrderByPaidAtAsc(
                PaymentStatus.APROVADO, from, endExclusive);
    }

    private Map<String, BigDecimal> revenueByMonth(List<Payment> approved) {
        var result = new LinkedHashMap<String, BigDecimal>();
        approved.stream().collect(Collectors.groupingBy(
                item -> item.getPaidAt().toLocalDate().withDayOfMonth(1), Collectors.reducing(
                        BigDecimal.ZERO, Payment::getAmount, BigDecimal::add)))
                .entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> result.put(entry.getKey().toString(), entry.getValue().setScale(2, RoundingMode.HALF_UP)));
        return result;
    }

    private Map<String, Double> occupancyByCourt(List<Reservation> period, LocalDate start, LocalDate end) {
        var result = new LinkedHashMap<String, Double>();
        for (var court : courts.findAll().stream().sorted(Comparator.comparing(Court::getName)).toList()) {
            result.put(court.getName(), occupancy(period.stream()
                    .filter(item -> item.getCourt().getId().equals(court.getId())).toList(), start, end, List.of(court)));
        }
        return result;
    }

    private double occupancy(List<Reservation> period, LocalDate start, LocalDate end, List<Court> capacityCourts) {
        if (capacityCourts.isEmpty()) return 0.0;
        var configuration = settings.findFirstByOrderByIdAsc().orElse(null);
        var opening = configuration == null ? LocalTime.of(8, 0) : configuration.getOpeningTime();
        var closing = configuration == null ? LocalTime.of(22, 0) : configuration.getClosingTime();
        var openDays = operatingDays(configuration);
        var businessDays = start.datesUntil(end.plusDays(1)).filter(date -> openDays.contains(date.getDayOfWeek())).count();
        var capacityMinutes = businessDays * Duration.between(opening, closing).toMinutes() * capacityCourts.size();
        if (capacityMinutes <= 0) return 0.0;
        var occupiedMinutes = period.stream().filter(this::effective).mapToLong(this::minutes).sum();
        return round(Math.min(100.0, occupiedMinutes * 100.0 / capacityMinutes));
    }

    private Set<DayOfWeek> operatingDays(PlatformSettings configuration) {
        if (configuration == null || configuration.getOperatingDays() == null) return EnumSet.allOf(DayOfWeek.class);
        return java.util.Arrays.stream(configuration.getOperatingDays().split(","))
                .filter(value -> !value.isBlank()).map(DayOfWeek::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(DayOfWeek.class)));
    }

    private List<Court> operableCourts() {
        return courts.findAll().stream().filter(item -> item.getStatus() == CourtStatus.DISPONIVEL).toList();
    }

    private Map<String, Long> reservationsByModality(List<Reservation> period) {
        var counts = period.stream().filter(item -> item.getStatus() != ReservationStatus.CANCELADA)
                .collect(Collectors.groupingBy(Reservation::getModality, Collectors.counting()));
        var result = new LinkedHashMap<String, Long>();
        counts.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .forEach(entry -> result.put(modalities.displayName(entry.getKey()), entry.getValue()));
        return result;
    }

    private Map<String, Long> reservationsByStatus(List<Reservation> period) {
        var result = new LinkedHashMap<String, Long>();
        period.stream().collect(Collectors.groupingBy(item -> item.getStatus().name(), Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> result.put(entry.getKey(), entry.getValue()));
        return result;
    }

    private List<String> topClients(List<Reservation> period) {
        return period.stream().filter(this::effective)
                .collect(Collectors.groupingBy(item -> item.getClient().getName(), Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey())).limit(5).map(Map.Entry::getKey).toList();
    }

    private String leadingModality(List<Reservation> period) {
        var code = mostFrequent(period.stream()
                .filter(item -> item.getStatus() != ReservationStatus.CANCELADA)
                .map(Reservation::getModality).toList(), null);
        return code == null ? "Sem dados" : modalities.displayName(code);
    }

    private String mostFrequent(List<String> values, String fallback) {
        return values.stream().filter(value -> value != null && !value.isBlank())
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(Map.Entry::getKey).findFirst().orElse(fallback);
    }

    private List<String> topValues(List<String> values, int limit) {
        return values.stream().collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                .entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey())).limit(limit).map(Map.Entry::getKey).toList();
    }

    private BigDecimal sumPayments(List<Payment> values) {
        return values.stream().map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private boolean effective(Reservation reservation) {
        return EFFECTIVE_STATUSES.contains(reservation.getStatus());
    }

    private long minutes(Reservation reservation) {
        return Duration.between(reservation.getStartTime(), reservation.getEndTime()).toMinutes();
    }

    private double weeklyFrequency(List<Reservation> completed, LocalDate today) {
        var start = today.minusDays(89);
        var count = completed.stream().filter(item -> !item.getDate().isBefore(start) && !item.getDate().isAfter(today)).count();
        return round(count / 13.0);
    }

    private int currentWeeklyStreak(List<Reservation> completed, LocalDate today) {
        var weeks = completed.stream().map(item -> item.getDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
                .collect(Collectors.toSet());
        var cursor = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var streak = 0;
        while (weeks.contains(cursor)) {
            streak++;
            cursor = cursor.minusWeeks(1);
        }
        return streak;
    }

    private Map<String, Object> championshipSummary(ChampionshipEvent item) {
        var result = new LinkedHashMap<String, Object>();
        result.put("id", item.getId());
        result.put("name", item.getName());
        result.put("modality", item.getModality());
        result.put("startDate", item.getStartDate());
        result.put("endDate", item.getEndDate());
        result.put("status", item.getStatus());
        return result;
    }

    private Map<String, Object> postSummary(CommunityPost item) {
        var result = new LinkedHashMap<String, Object>();
        result.put("id", item.getId());
        result.put("authorId", item.getAuthor().getId());
        result.put("authorName", item.getAuthor().getName());
        result.put("content", item.getContent());
        result.put("type", item.getType());
        result.put("modality", item.getModality());
        result.put("likes", item.getLikes());
        result.put("comments", item.getComments());
        result.put("createdAt", item.getCreatedAt());
        return result;
    }

    private String display(LocalTime time) {
        return String.format("%02d:%02d", time.getHour(), time.getMinute());
    }

    private String dayName(DayOfWeek day) {
        return switch (day) {
            case MONDAY -> "Segunda-feira";
            case TUESDAY -> "Terça-feira";
            case WEDNESDAY -> "Quarta-feira";
            case THURSDAY -> "Quinta-feira";
            case FRIDAY -> "Sexta-feira";
            case SATURDAY -> "Sábado";
            case SUNDAY -> "Domingo";
        };
    }

    private double round(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    private void validatePeriod(LocalDate start, LocalDate end) {
        if (end.isBefore(start)) throw new BusinessException("A data final deve ser igual ou posterior à data inicial.");
        if (java.time.temporal.ChronoUnit.DAYS.between(start, end) > 730) {
            throw new BusinessException("O período do relatório deve ter no máximo 731 dias.");
        }
    }
}
