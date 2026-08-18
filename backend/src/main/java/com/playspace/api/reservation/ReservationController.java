package com.playspace.api.reservation;

import com.playspace.api.modality.SportModalityService;
import com.playspace.api.security.CurrentUserService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {
    private final ReservationRepository reservations;
    private final ReservationService service;
    private final CurrentUserService currentUser;
    private final SportModalityService modalities;

    public ReservationController(ReservationRepository reservations, ReservationService service,
            CurrentUserService currentUser, SportModalityService modalities) {
        this.reservations = reservations;
        this.service = service;
        this.currentUser = currentUser;
        this.modalities = modalities;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    List<ReservationResponse> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) Long courtId,
            @RequestParam(required = false) String modality
    ) {
        var normalizedSearch = search == null || search.isBlank() ? null : search.strip().toLowerCase(Locale.ROOT);
        var normalizedModality = modality == null || modality.isBlank() ? null : modalities.resolveCode(modality);
        Specification<Reservation> specification = Specification.where(null);
        if (status != null) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("status"), status));
        }
        if (date != null) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("date"), date));
        }
        if (courtId != null) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("court").get("id"), courtId));
        }
        if (normalizedModality != null) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("modality"), normalizedModality));
        }
        if (normalizedSearch != null) {
            var pattern = "%" + normalizedSearch + "%";
            specification = specification.and((root, query, builder) -> builder.or(
                    builder.like(builder.lower(root.get("code")), pattern),
                    builder.like(builder.lower(root.get("client").get("name")), pattern),
                    builder.like(builder.lower(root.get("court").get("name")), pattern)
            ));
        }
        var sort = Sort.by(Sort.Order.desc("date"), Sort.Order.desc("startTime"));
        return reservations.findAll(specification, sort).stream()
                .map(ReservationResponse::from)
                .toList();
    }

    @GetMapping("/my")
    List<ReservationResponse> myReservations() {
        return reservations.findByClientIdOrderByDateDescStartTimeDesc(currentUser.user().getId()).stream()
                .map(ReservationResponse::from)
                .toList();
    }

    @GetMapping("/week")
    @PreAuthorize("hasRole('ADMIN')")
    List<ReservationResponse> week(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        return reservations.findByDateBetweenOrderByDateAscStartTimeAsc(start, end).stream()
                .map(ReservationResponse::from)
                .toList();
    }

    @GetMapping("/availability")
    List<ReservationAvailability> availability(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        return service.availability(start, end);
    }

    @PostMapping
    ReservationResponse create(@Valid @RequestBody ReservationRequest request) {
        return ReservationResponse.from(service.create(request, currentUser.user()));
    }

    @PutMapping("/{id}")
    ReservationResponse update(@PathVariable Long id, @Valid @RequestBody ReservationRequest request) {
        return ReservationResponse.from(service.update(id, request, currentUser.user()));
    }

    @PutMapping("/{id}/status/{status}")
    @PreAuthorize("hasRole('ADMIN')")
    ReservationResponse updateStatus(@PathVariable Long id, @PathVariable ReservationStatus status) {
        return ReservationResponse.from(service.updateStatus(id, status, currentUser.user()));
    }

    @PutMapping("/{id}/cancel")
    ReservationResponse cancel(@PathVariable Long id) {
        return ReservationResponse.from(service.cancel(id, currentUser.user()));
    }
}
