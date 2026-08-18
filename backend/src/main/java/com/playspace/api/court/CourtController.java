package com.playspace.api.court;

import com.playspace.api.common.AuditService;
import com.playspace.api.common.ConflictException;
import com.playspace.api.common.NotFoundException;
import com.playspace.api.modality.SportModalityService;
import com.playspace.api.reservation.ReservationRepository;
import com.playspace.api.reservation.ReservationStatus;
import com.playspace.api.security.CurrentUserService;
import com.playspace.api.settings.BusinessTimeService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/courts")
public class CourtController {
    private static final List<ReservationStatus> OCCUPYING_STATUSES = List.of(
            ReservationStatus.PENDENTE,
            ReservationStatus.CONFIRMADA,
            ReservationStatus.EM_ANDAMENTO
    );

    private final CourtRepository courts;
    private final ReservationRepository reservations;
    private final CurrentUserService currentUser;
    private final AuditService audit;
    private final SportModalityService modalities;
    private final BusinessTimeService businessTime;

    public CourtController(
            CourtRepository courts,
            ReservationRepository reservations,
            CurrentUserService currentUser,
            AuditService audit,
            SportModalityService modalities,
            BusinessTimeService businessTime
    ) {
        this.courts = courts;
        this.reservations = reservations;
        this.currentUser = currentUser;
        this.audit = audit;
        this.modalities = modalities;
        this.businessTime = businessTime;
    }

    @GetMapping
    List<Court> list() {
        return courts.findAll();
    }

    @GetMapping("/{id}")
    Court get(@PathVariable Long id) {
        return courts.findById(id).orElseThrow(() -> new NotFoundException("Quadra não encontrada."));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Court create(@Valid @RequestBody Court court) {
        court.setId(null);
        court.setModality(modalities.requireActive(court.getModality()).getCode());
        var saved = courts.save(court);
        audit.record(currentUser.user(), "Criou a quadra " + saved.getName(), "QUADRA");
        return saved;
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional
    public Court update(@PathVariable Long id, @Valid @RequestBody Court payload) {
        var court = courts.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Quadra não encontrada."));
        if (court.getStatus() == CourtStatus.DISPONIVEL && payload.getStatus() != CourtStatus.DISPONIVEL) {
            ensureNoFutureReservations(court.getId());
        }
        court.setName(payload.getName());
        court.setModality(modalities.requireActive(payload.getModality()).getCode());
        court.setDescription(payload.getDescription());
        court.setPricePerHour(payload.getPricePerHour());
        court.setPlayerCapacity(payload.getPlayerCapacity());
        court.setStatus(payload.getStatus());
        court.setImageUrl(payload.getImageUrl());
        court.setLocation(payload.getLocation());
        court.setLighting(payload.isLighting());
        court.setCovered(payload.isCovered());
        court.setRating(payload.getRating());
        var saved = courts.save(court);
        audit.record(currentUser.user(), "Atualizou a quadra " + saved.getName(), "QUADRA");
        return saved;
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void delete(@PathVariable Long id) {
        var court = courts.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Quadra não encontrada."));
        ensureNoFutureReservations(court.getId());
        court.setStatus(CourtStatus.INDISPONIVEL);
        courts.save(court);
        audit.record(currentUser.user(), "Inativou a quadra " + court.getName(), "QUADRA");
    }

    private void ensureNoFutureReservations(Long courtId) {
        var now = businessTime.now();
        if (reservations.existsFutureOccupyingForCourt(courtId, OCCUPYING_STATUSES, now.toLocalDate(), now.toLocalTime())) {
            throw new ConflictException(
                    "A quadra possui reservas futuras ativas. Cancele ou transfira essas reservas antes de indisponibilizá-la."
            );
        }
    }
}
