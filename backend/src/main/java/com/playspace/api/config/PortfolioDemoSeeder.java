package com.playspace.api.config;

import com.playspace.api.common.ActivityLog;
import com.playspace.api.common.ActivityLogRepository;
import com.playspace.api.community.CommunityComment;
import com.playspace.api.community.CommunityCommentRepository;
import com.playspace.api.community.CommunityPost;
import com.playspace.api.community.CommunityPostLike;
import com.playspace.api.community.CommunityPostLikeRepository;
import com.playspace.api.community.CommunityPostRepository;
import com.playspace.api.community.Review;
import com.playspace.api.community.ReviewRepository;
import com.playspace.api.court.Court;
import com.playspace.api.court.CourtRepository;
import com.playspace.api.court.CourtStatus;
import com.playspace.api.modality.SportModalityRepository;
import com.playspace.api.modality.SportModalityRequest;
import com.playspace.api.modality.SportModalityService;
import com.playspace.api.notification.Notification;
import com.playspace.api.notification.NotificationRepository;
import com.playspace.api.payment.Payment;
import com.playspace.api.payment.PaymentMethod;
import com.playspace.api.payment.PaymentRepository;
import com.playspace.api.payment.PaymentStatus;
import com.playspace.api.reservation.Reservation;
import com.playspace.api.reservation.ReservationRepository;
import com.playspace.api.reservation.ReservationStatus;
import com.playspace.api.user.AppUser;
import com.playspace.api.user.Role;
import com.playspace.api.user.UserRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Conjunto de dados de portfólio, habilitado exclusivamente no profile demo.
 * Os registros possuem chaves de negócio estáveis e podem ser reconciliados sem
 * duplicar nem apagar dados criados pelo usuário.
 */
@Component
@Profile("demo")
public class PortfolioDemoSeeder {
    private static final String RESERVATION_PREFIX = "PS-DEMO-";
    private static final String PAYMENT_PREFIX = "PAY-DEMO-";
    private static final ZoneOffset DEMO_OFFSET = ZoneOffset.of("-03:00");

    private final UserRepository users;
    private final CourtRepository courts;
    private final ReservationRepository reservations;
    private final PaymentRepository payments;
    private final ReviewRepository reviews;
    private final NotificationRepository notifications;
    private final ActivityLogRepository activities;
    private final CommunityPostRepository posts;
    private final CommunityCommentRepository comments;
    private final CommunityPostLikeRepository likes;
    private final SportModalityRepository modalities;
    private final SportModalityService modalityService;
    private final PasswordEncoder passwordEncoder;

    public PortfolioDemoSeeder(
            UserRepository users,
            CourtRepository courts,
            ReservationRepository reservations,
            PaymentRepository payments,
            ReviewRepository reviews,
            NotificationRepository notifications,
            ActivityLogRepository activities,
            CommunityPostRepository posts,
            CommunityCommentRepository comments,
            CommunityPostLikeRepository likes,
            SportModalityRepository modalities,
            SportModalityService modalityService,
            PasswordEncoder passwordEncoder
    ) {
        this.users = users;
        this.courts = courts;
        this.reservations = reservations;
        this.payments = payments;
        this.reviews = reviews;
        this.notifications = notifications;
        this.activities = activities;
        this.posts = posts;
        this.comments = comments;
        this.likes = likes;
        this.modalities = modalities;
        this.modalityService = modalityService;
        this.passwordEncoder = passwordEncoder;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Order(0)
    @Transactional
    public void seed() {
        ensureModality();
        var demoUsers = ensureUsers();
        var demoCourts = ensureCourts();
        var seededReservations = ensureReservations(demoUsers, demoCourts);
        ensurePayments(seededReservations);
        ensureReviews(seededReservations);
        reconcileUserMetrics(demoUsers, seededReservations);
        ensureNotifications(demoUsers, seededReservations);
        ensureActivities();
        ensureCommunity(demoUsers);
    }

    private void ensureModality() {
        if (!modalities.existsByCode("VOLEI_DE_AREIA")) {
            modalityService.create(new SportModalityRequest(
                    "VOLEI_DE_AREIA", "Vôlei de Areia", new BigDecimal("105.00")
            ));
        }
    }

    private List<AppUser> ensureUsers() {
        var definitions = List.of(
                new DemoUser("Matheus Santos", "admin@playspace.com", Role.ADMIN, true, "São Paulo", "BEACH_TENNIS", "Administrador", "Admin@123"),
                new DemoUser("Marina Costa", "cliente@playspace.com", Role.CLIENTE, true, "São Paulo", "BEACH_TENNIS", "Intermediário", "Cliente@123"),
                new DemoUser("Lucas Alves", "lucas@playspace.com", Role.CLIENTE, true, "Campinas", "SOCIETY", "Avançado", "Cliente@123"),
                new DemoUser("Carlos Nunes", "carlos@playspace.com", Role.CLIENTE, true, "Santos", "FUTEVOLEI", "Intermediário", "Cliente@123"),
                new DemoUser("Beatriz Lima", "bia@playspace.com", Role.CLIENTE, true, "São Paulo", "TENIS", "Iniciante", "Cliente@123"),
                new DemoUser("João Pereira", "joao@playspace.com", Role.CLIENTE, true, "Osasco", "BASQUETE", "Avançado", "Cliente@123"),
                new DemoUser("Renata Oliveira", "gestora@playspace.com", Role.ADMIN, true, "São Paulo", "VOLEI_DE_AREIA", "Administradora", "Admin@123"),
                new DemoUser("Ana Clara Rocha", "ana.rocha@playspace.com", Role.CLIENTE, true, "São Paulo", "VOLEI_DE_AREIA", "Intermediário", "Cliente@123"),
                new DemoUser("Bruno Martins", "bruno.martins@playspace.com", Role.CLIENTE, true, "Guarulhos", "SOCIETY", "Avançado", "Cliente@123"),
                new DemoUser("Camila Torres", "camila.torres@playspace.com", Role.CLIENTE, true, "São Paulo", "TENIS", "Intermediário", "Cliente@123"),
                new DemoUser("Diego Ferreira", "diego.ferreira@playspace.com", Role.CLIENTE, true, "Santo André", "FUTEVOLEI", "Iniciante", "Cliente@123"),
                new DemoUser("Eduarda Melo", "eduarda.melo@playspace.com", Role.CLIENTE, true, "São Paulo", "BEACH_TENNIS", "Avançado", "Cliente@123"),
                new DemoUser("Felipe Azevedo", "felipe.azevedo@playspace.com", Role.CLIENTE, true, "Barueri", "BASQUETE", "Intermediário", "Cliente@123"),
                new DemoUser("Gabriela Freitas", "gabriela.freitas@playspace.com", Role.CLIENTE, true, "São Paulo", "VOLEI", "Iniciante", "Cliente@123"),
                new DemoUser("Henrique Dias", "henrique.dias@playspace.com", Role.CLIENTE, true, "Campinas", "SOCIETY", "Intermediário", "Cliente@123"),
                new DemoUser("Isabela Moura", "isabela.moura@playspace.com", Role.CLIENTE, true, "São Paulo", "TENIS", "Avançado", "Cliente@123"),
                new DemoUser("Rafael Cardoso", "rafael.cardoso@playspace.com", Role.CLIENTE, true, "Santos", "BEACH_TENNIS", "Intermediário", "Cliente@123"),
                new DemoUser("Sofia Ribeiro", "sofia.ribeiro@playspace.com", Role.CLIENTE, true, "São Paulo", "VOLEI_DE_AREIA", "Iniciante", "Cliente@123"),
                new DemoUser("Thiago Moraes", "thiago.moraes@playspace.com", Role.CLIENTE, true, "Osasco", "BASQUETE", "Avançado", "Cliente@123"),
                new DemoUser("Vinícius Lopes", "vinicius.lopes@playspace.com", Role.CLIENTE, false, "São Paulo", "FUTEVOLEI", "Intermediário", "Cliente@123")
        );

        var result = new ArrayList<AppUser>();
        for (var definition : definitions) {
            var existing = users.findByEmailIgnoreCase(definition.email());
            var user = existing.orElseGet(AppUser::new);
            if (existing.isEmpty()) {
                user.setPassword(passwordEncoder.encode(definition.password()));
            }
            user.setName(definition.name());
            user.setEmail(definition.email().toLowerCase(Locale.ROOT));
            user.setRole(definition.role());
            user.setActive(definition.active());
            user.setCity(definition.city());
            user.setPhone("(11) 9" + String.format("%04d-%04d", 1000 + result.size() * 37, 2000 + result.size() * 53));
            user.setBio(definition.role() == Role.ADMIN
                    ? "Gestão da operação PlaySpace e experiência dos jogadores."
                    : "Jogador da comunidade PlaySpace em busca de partidas equilibradas e novos parceiros.");
            user.setAvailability("Dias úteis após as 18h e finais de semana pela manhã.");
            if (user.getMemberSince() == null) {
                user.setMemberSince(LocalDate.now().minusMonths(5 + result.size() % 16));
            }
            user.setFavoriteModality(definition.modality());
            user.setSportsLevel(definition.level());
            user.setPracticedSports(new LinkedHashSet<>(Set.of(definition.modality())));
            user.setAchievements(new LinkedHashSet<>(Set.of("Primeira Reserva")));
            result.add(users.save(user));
        }
        return result;
    }

    private List<Court> ensureCourts() {
        var definitions = List.of(
                new DemoCourt("Quadra Aurora", "BEACH_TENNIS", "Areia premium, iluminação profissional e arquibancada compacta.", "Setor A", "120.00", 4, CourtStatus.DISPONIVEL, true, false, 4.9),
                new DemoCourt("Quadra Pulse", "FUTEVOLEI", "Espaço aberto com rede oficial, piso drenante e visual de clube.", "Setor B", "110.00", 6, CourtStatus.DISPONIVEL, true, false, 4.7),
                new DemoCourt("Arena Summit", "SOCIETY", "Campo Society coberto com grama sintética nova e placar digital.", "Setor C", "180.00", 12, CourtStatus.DISPONIVEL, true, true, 4.8),
                new DemoCourt("Studio Tênis", "TENIS", "Quadra rápida com marcação profissional e área técnica.", "Setor D", "115.00", 4, CourtStatus.DISPONIVEL, true, true, 4.6),
                new DemoCourt("Hangar Vôlei", "VOLEI", "Quadra coberta em manutenção programada para renovação do piso modular.", "Setor E", "95.00", 12, CourtStatus.EM_MANUTENCAO, true, true, 4.4),
                new DemoCourt("Court Neon", "BASQUETE", "Meia quadra urbana para treinos, duelos e eventos noturnos.", "Setor F", "90.00", 10, CourtStatus.DISPONIVEL, true, false, 4.5),
                new DemoCourt("Arena Dunas", "VOLEI_DE_AREIA", "Areia tratada, rede oficial e área de descanso para partidas ao ar livre.", "Setor G", "105.00", 12, CourtStatus.DISPONIVEL, true, false, 4.8),
                new DemoCourt("Ginásio Vertex", "BASQUETE", "Quadra completa coberta, tabelas profissionais e placar eletrônico.", "Setor H", "150.00", 10, CourtStatus.DISPONIVEL, true, true, 4.7)
        );
        var byName = courts.findAll().stream().collect(Collectors.toMap(
                court -> court.getName().toLowerCase(Locale.ROOT), Function.identity(), (first, ignored) -> first
        ));
        for (var definition : definitions) {
            var key = definition.name().toLowerCase(Locale.ROOT);
            var court = byName.getOrDefault(key, new Court());
            court.setName(definition.name());
            court.setModality(definition.modality());
            court.setDescription(definition.description());
            court.setLocation(definition.location());
            court.setPricePerHour(new BigDecimal(definition.price()));
            court.setPlayerCapacity(definition.capacity());
            court.setStatus(definition.status());
            court.setLighting(definition.lighting());
            court.setCovered(definition.covered());
            court.setRating(definition.rating());
            court.setImageUrl(null);
            byName.put(key, courts.save(court));
        }
        // Only seed-owned courts feed the deterministic operational history. Existing
        // customer courts remain untouched and are never repurposed by the demo seed.
        return definitions.stream()
                .map(definition -> byName.get(definition.name().toLowerCase(Locale.ROOT)))
                .sorted(Comparator.comparing(Court::getName))
                .toList();
    }

    private List<Reservation> ensureReservations(List<AppUser> demoUsers, List<Court> demoCourts) {
        var clients = demoUsers.stream()
                .filter(user -> user.getRole() == Role.CLIENTE && user.isActive())
                .sorted(Comparator.comparing(AppUser::getEmail))
                .toList();
        var availableCourts = demoCourts.stream()
                .filter(court -> court.getStatus() == CourtStatus.DISPONIVEL)
                .sorted(Comparator.comparing(Court::getName))
                .toList();
        if (clients.isEmpty() || availableCourts.isEmpty()) {
            return List.of();
        }

        var today = LocalDate.now();
        var weekStart = today.minusDays(today.getDayOfWeek().getValue() - 1L);
        var result = new ArrayList<Reservation>();
        for (int index = 0; index < 168; index++) {
            var number = index + 1;
            var code = RESERVATION_PREFIX + String.format("%03d", number);
            var reservation = reservations.findByCode(code).orElseGet(Reservation::new);
            LocalDate date;
            int scheduleIndex;
            if (index < 84) {
                date = today.minusDays(84L - index);
                scheduleIndex = index;
            } else if (index < 154) {
                var currentWeekIndex = index - 84;
                date = weekStart.plusDays(currentWeekIndex / 10L);
                scheduleIndex = currentWeekIndex;
            } else {
                var futureIndex = index - 154;
                date = today.plusDays(8L + futureIndex / availableCourts.size());
                scheduleIndex = futureIndex + availableCourts.size() * 5;
            }
            var court = availableCourts.get(scheduleIndex % availableCourts.size());
            var client = clients.get(index % clients.size());
            var start = LocalTime.of(8 + ((scheduleIndex / availableCourts.size()) % 7) * 2, 0);
            var durationHours = index >= 84 && index < 154 ? 2 : (index % 5 == 0 ? 2 : 1);
            var end = start.plusHours(durationHours);
            var status = statusFor(date, index);

            reservation.setCode(code);
            reservation.setClient(client);
            reservation.setCourt(court);
            reservation.setModality(court.getModality());
            reservation.setDate(date);
            reservation.setStartTime(start);
            reservation.setEndTime(end);
            reservation.setPlayers(Math.min(court.getPlayerCapacity(), 2 + index % 5));
            reservation.setTotalValue(court.getPricePerHour()
                    .multiply(BigDecimal.valueOf(Duration.between(start, end).toMinutes()))
                    .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP));
            reservation.setStatus(status);
            reservation.setPaymentMethod(paymentMethodFor(index));
            reservation.setNotes("Reserva de demonstração vinculada ao histórico operacional do PlaySpace.");
            reservation.setHistory(historyFor(status));
            result.add(reservations.save(reservation));
        }
        return result;
    }

    private ReservationStatus statusFor(LocalDate date, int index) {
        if (date.isBefore(LocalDate.now())) {
            return index % 9 == 8 ? ReservationStatus.CANCELADA : ReservationStatus.CONCLUIDA;
        }
        if (date.isEqual(LocalDate.now())) {
            return ReservationStatus.CONFIRMADA;
        }
        if (index % 7 == 0) {
            return ReservationStatus.CANCELADA;
        }
        return index % 3 == 0 ? ReservationStatus.PENDENTE : ReservationStatus.CONFIRMADA;
    }

    private PaymentMethod paymentMethodFor(int index) {
        return switch (index % 3) {
            case 0 -> PaymentMethod.PIX;
            case 1 -> PaymentMethod.CARTAO_CREDITO;
            default -> PaymentMethod.CARTAO_DEBITO;
        };
    }

    private String historyFor(ReservationStatus status) {
        return switch (status) {
            case CONCLUIDA -> "Reserva criada; pagamento aprovado; check-in realizado; partida concluída.";
            case CANCELADA -> "Reserva criada; cancelamento registrado conforme a política vigente.";
            case PENDENTE -> "Reserva criada; aguardando confirmação do pagamento.";
            case CONFIRMADA -> "Reserva criada; pagamento aprovado; horário confirmado na agenda.";
            case EM_ANDAMENTO -> "Reserva criada; pagamento aprovado; check-in realizado.";
        };
    }

    private void ensurePayments(List<Reservation> seededReservations) {
        var byTransaction = payments.findAll().stream()
                .filter(payment -> payment.getTransactionCode() != null)
                .collect(Collectors.toMap(Payment::getTransactionCode, Function.identity(), (first, ignored) -> first));
        var today = LocalDate.now();
        for (int index = 0; index < seededReservations.size(); index++) {
            var reservation = seededReservations.get(index);
            var suffix = reservation.getCode().substring(RESERVATION_PREFIX.length());
            var transactionCode = PAYMENT_PREFIX + suffix;
            var payment = byTransaction.getOrDefault(transactionCode, new Payment());
            var status = switch (reservation.getStatus()) {
                case CANCELADA -> PaymentStatus.CANCELADO;
                case PENDENTE -> index % 11 == 0 ? PaymentStatus.RECUSADO : PaymentStatus.PENDENTE;
                default -> PaymentStatus.APROVADO;
            };
            payment.setReservation(reservation);
            payment.setMethod(reservation.getPaymentMethod());
            payment.setAmount(reservation.getTotalValue());
            payment.setTransactionCode(transactionCode);
            payment.setStatus(status);
            if (status == PaymentStatus.APROVADO) {
                var paidDate = reservation.getDate().isAfter(today)
                        ? today.minusDays(index % 6)
                        : reservation.getDate().minusDays(2);
                payment.setPaidAt(OffsetDateTime.of(paidDate, LocalTime.of(14, 30), DEMO_OFFSET));
                payment.setRefundedAt(null);
            } else {
                payment.setPaidAt(null);
                payment.setRefundedAt(null);
            }
            byTransaction.put(transactionCode, payments.save(payment));
        }
    }

    private void ensureReviews(List<Reservation> seededReservations) {
        var existingByReservation = reviews.findAll().stream().collect(Collectors.toMap(
                review -> review.getReservation().getId(), Function.identity(), (first, ignored) -> first
        ));
        var messages = List.of(
                "Equipe atenciosa, quadra impecável e confirmação rápida.",
                "Estrutura muito bem cuidada e iluminação excelente para o jogo noturno.",
                "Agenda pontual, acesso simples e ótima experiência do início ao fim.",
                "Preço coerente com a qualidade da quadra e do atendimento.",
                "Voltarei a reservar: ambiente organizado e experiência muito fluida."
        );
        var completed = seededReservations.stream()
                .filter(reservation -> reservation.getStatus() == ReservationStatus.CONCLUIDA)
                .limit(24)
                .toList();
        for (int index = 0; index < completed.size(); index++) {
            var reservation = completed.get(index);
            var review = existingByReservation.getOrDefault(reservation.getId(), new Review());
            var base = index % 4 == 0 ? 4 : 5;
            review.setReservation(reservation);
            review.setUser(reservation.getClient());
            review.setCourt(reservation.getCourt());
            review.setCleaning(base);
            review.setLighting(5);
            review.setOrganization(index % 5 == 0 ? 4 : 5);
            review.setService(5);
            review.setCourtQuality(index % 6 == 0 ? 4 : 5);
            review.setAverage((review.getCleaning() + review.getLighting() + review.getOrganization()
                    + review.getService() + review.getCourtQuality()) / 5.0);
            review.setComment(messages.get(index % messages.size()));
            reviews.save(review);
        }
    }

    private void reconcileUserMetrics(List<AppUser> demoUsers, List<Reservation> seededReservations) {
        var byClient = seededReservations.stream().collect(Collectors.groupingBy(
                reservation -> reservation.getClient().getId(), LinkedHashMap::new, Collectors.toList()
        ));
        for (var user : demoUsers) {
            if (user.getRole() != Role.CLIENTE) {
                continue;
            }
            var history = byClient.getOrDefault(user.getId(), List.of());
            var completed = history.stream().filter(item -> item.getStatus() == ReservationStatus.CONCLUIDA).toList();
            var canceled = history.stream().filter(item -> item.getStatus() == ReservationStatus.CANCELADA).count();
            var hours = completed.stream().mapToLong(item -> Duration.between(item.getStartTime(), item.getEndTime()).toMinutes()).sum() / 60.0;
            user.setReservationsDone((int) history.stream().filter(item -> item.getStatus() != ReservationStatus.CANCELADA).count());
            user.setMatchesPlayed(completed.size());
            user.setHoursOnCourt(hours);
            user.setAttendanceRate(completed.isEmpty() ? 100 : Math.round(completed.size() * 1000.0 / (completed.size() + canceled)) / 10.0);
            if (completed.size() >= 3) {
                user.setAchievements(new LinkedHashSet<>(Set.of("Primeira Reserva", "Sequência Ativa")));
            }
            users.save(user);
        }
    }

    private void ensureNotifications(List<AppUser> demoUsers, List<Reservation> seededReservations) {
        var existing = notifications.findAll().stream().map(notificationKey()).collect(Collectors.toSet());
        var nextByClient = seededReservations.stream()
                .filter(item -> item.getDate().isAfter(LocalDate.now()) && item.getStatus() == ReservationStatus.CONFIRMADA)
                .collect(Collectors.toMap(item -> item.getClient().getId(), Function.identity(),
                        (first, second) -> first.getDate().isBefore(second.getDate()) ? first : second));
        var activeUsers = demoUsers.stream().filter(AppUser::isActive).toList();
        for (int index = 0; index < activeUsers.size(); index++) {
            var user = activeUsers.get(index);
            var next = nextByClient.get(user.getId());
            if (next != null) {
                saveNotification(existing, user, "Reserva confirmada",
                        next.getCourt().getName() + " está reservada para " + next.getDate() + " às " + next.getStartTime() + ".",
                        "RESERVA", index % 3 == 0);
            }
            saveNotification(existing, user, "Open PlaySpace em destaque",
                    "As inscrições para o campeonato de Beach Tennis estão abertas.",
                    "CAMPEONATO", index % 4 == 0);
        }
        var admin = activeUsers.stream().filter(user -> user.getRole() == Role.ADMIN).findFirst().orElse(null);
        if (admin != null) {
            saveNotification(existing, admin, "Operação atualizada",
                    "Reservas, pagamentos e agenda foram reconciliados com os dados de demonstração.",
                    "SISTEMA", false);
        }
    }

    private Function<Notification, String> notificationKey() {
        return item -> item.getUser().getId() + "|" + item.getTitle() + "|" + item.getMessage();
    }

    private void saveNotification(
            Set<String> existing,
            AppUser user,
            String title,
            String message,
            String type,
            boolean read
    ) {
        var key = user.getId() + "|" + title + "|" + message;
        if (!existing.add(key)) {
            return;
        }
        var notification = new Notification();
        notification.setUser(user);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setType(type);
        notification.setRead(read);
        notifications.save(notification);
    }

    private void ensureActivities() {
        var definitions = List.of(
                new DemoActivity("Marina Costa", "Pagamento PIX aprovado para a Quadra Aurora", "PAGAMENTO"),
                new DemoActivity("Lucas Alves", "Reserva concluída na Arena Summit", "RESERVA"),
                new DemoActivity("Ana Clara Rocha", "Inscrição realizada no Open PlaySpace", "CAMPEONATO"),
                new DemoActivity("Renata Oliveira", "Preço da Arena Dunas revisado", "QUADRA"),
                new DemoActivity("Camila Torres", "Avaliação de 5 estrelas publicada", "AVALIAÇÃO"),
                new DemoActivity("Bruno Martins", "Novo comentário no feed da comunidade", "COMUNIDADE"),
                new DemoActivity("Eduarda Melo", "Reserva futura confirmada", "RESERVA"),
                new DemoActivity("PlaySpace", "Agenda semanal sincronizada", "SISTEMA")
        );
        var existing = activities.findAll().stream()
                .map(item -> item.getActor() + "|" + item.getAction() + "|" + item.getCategory())
                .collect(Collectors.toSet());
        for (var definition : definitions) {
            var key = definition.actor() + "|" + definition.action() + "|" + definition.category();
            if (!existing.add(key)) {
                continue;
            }
            var activity = new ActivityLog();
            activity.setActor(definition.actor());
            activity.setAction(definition.action());
            activity.setCategory(definition.category());
            activities.save(activity);
        }
    }

    private void ensureCommunity(List<AppUser> demoUsers) {
        var clients = demoUsers.stream().filter(user -> user.getRole() == Role.CLIENTE && user.isActive()).toList();
        if (clients.size() < 6) {
            return;
        }
        var definitions = List.of(
                new DemoPost(0, "Partida concluída na Arena Dunas. A areia está excelente!", "RESERVA", "VOLEI_DE_AREIA"),
                new DemoPost(2, "Procuro dupla intermediária para Beach Tennis no sábado pela manhã.", "PARCEIROS", "BEACH_TENNIS"),
                new DemoPost(4, "Minha primeira aula de Tênis no PlaySpace foi ótima.", "COMUNIDADE", "TENIS"),
                new DemoPost(6, "Quem anima fechar um time de Society para a próxima liga?", "PARCEIROS", "SOCIETY"),
                new DemoPost(8, "Treino de Basquete confirmado no Ginásio Vertex.", "RESERVA", "BASQUETE"),
                new DemoPost(10, "Inscrição feita no Open PlaySpace. Nos vemos nas quadras!", "CAMPEONATO", "BEACH_TENNIS")
        );
        var seededPosts = new ArrayList<CommunityPost>();
        for (var definition : definitions) {
            var author = clients.get(definition.authorIndex() % clients.size());
            var post = posts.findAll().stream()
                    .filter(item -> item.getAuthor().getId().equals(author.getId()) && item.getContent().equals(definition.content()))
                    .findFirst()
                    .orElseGet(() -> {
                        var created = new CommunityPost();
                        created.setAuthor(author);
                        created.setContent(definition.content());
                        created.setType(definition.type());
                        created.setModality(definition.modality());
                        return posts.save(created);
                    });
            seededPosts.add(post);
        }

        for (int postIndex = 0; postIndex < seededPosts.size(); postIndex++) {
            var post = seededPosts.get(postIndex);
            for (int offset = 1; offset <= 4; offset++) {
                var user = clients.get((postIndex + offset) % clients.size());
                if (!user.getId().equals(post.getAuthor().getId()) && !likes.existsByPostIdAndUserId(post.getId(), user.getId())) {
                    var like = new CommunityPostLike();
                    like.setPost(post);
                    like.setUser(user);
                    likes.save(like);
                }
            }
            var commentTexts = List.of(
                    "Ótima ideia! Tenho disponibilidade e vou chamar você.",
                    "Que bom saber. Essa quadra também está na minha lista."
            );
            for (int commentIndex = 0; commentIndex < commentTexts.size(); commentIndex++) {
                var author = clients.get((postIndex + commentIndex + 5) % clients.size());
                var content = commentTexts.get(commentIndex);
                if (!comments.existsByPostIdAndAuthorIdAndContent(post.getId(), author.getId(), content)) {
                    var comment = new CommunityComment();
                    comment.setPost(post);
                    comment.setAuthor(author);
                    comment.setContent(content);
                    comments.save(comment);
                }
            }
            post.setLikes(Math.toIntExact(likes.countByPostId(post.getId())));
            post.setComments(Math.toIntExact(comments.countByPostId(post.getId())));
            posts.save(post);
        }
    }

    private record DemoUser(
            String name,
            String email,
            Role role,
            boolean active,
            String city,
            String modality,
            String level,
            String password
    ) {
    }

    private record DemoCourt(
            String name,
            String modality,
            String description,
            String location,
            String price,
            int capacity,
            CourtStatus status,
            boolean lighting,
            boolean covered,
            double rating
    ) {
    }

    private record DemoActivity(String actor, String action, String category) {
    }

    private record DemoPost(int authorIndex, String content, String type, String modality) {
    }
}
