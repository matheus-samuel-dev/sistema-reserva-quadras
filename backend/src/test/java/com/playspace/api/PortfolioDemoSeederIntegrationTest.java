package com.playspace.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.playspace.api.championship.ChampionshipEnrollmentRepository;
import com.playspace.api.common.ActivityLogRepository;
import com.playspace.api.community.CommunityCommentRepository;
import com.playspace.api.community.CommunityPostLikeRepository;
import com.playspace.api.community.CommunityPostRepository;
import com.playspace.api.community.ReviewRepository;
import com.playspace.api.config.PortfolioDemoSeeder;
import com.playspace.api.court.CourtRepository;
import com.playspace.api.notification.NotificationRepository;
import com.playspace.api.payment.PaymentRepository;
import com.playspace.api.reservation.ReservationRepository;
import com.playspace.api.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(properties =
        "spring.datasource.url=jdbc:h2:mem:playspace-portfolio-seed;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@ActiveProfiles({"test", "demo"})
class PortfolioDemoSeederIntegrationTest {
    @Autowired PortfolioDemoSeeder seeder;
    @Autowired UserRepository users;
    @Autowired CourtRepository courts;
    @Autowired ReservationRepository reservations;
    @Autowired PaymentRepository payments;
    @Autowired ReviewRepository reviews;
    @Autowired NotificationRepository notifications;
    @Autowired ActivityLogRepository activities;
    @Autowired CommunityPostRepository posts;
    @Autowired CommunityCommentRepository comments;
    @Autowired CommunityPostLikeRepository likes;
    @Autowired ChampionshipEnrollmentRepository enrollments;

    @Test
    void portfolioDatasetIsCoherentAndIdempotent() {
        var first = snapshot();

        seeder.seed();

        assertThat(snapshot()).isEqualTo(first);
        assertThat(first.users()).isBetween(15L, 25L);
        assertThat(first.courts()).isGreaterThanOrEqualTo(8);
        assertThat(first.reservations()).isGreaterThanOrEqualTo(150);
        assertThat(first.payments()).isGreaterThanOrEqualTo(first.reservations());
        assertThat(first.reviews()).isGreaterThanOrEqualTo(20);
        assertThat(first.notifications()).isGreaterThanOrEqualTo(30);
        assertThat(first.posts()).isGreaterThanOrEqualTo(10);
        assertThat(first.comments()).isGreaterThanOrEqualTo(10);
        assertThat(first.likes()).isGreaterThanOrEqualTo(20);
        assertThat(first.enrollments()).isGreaterThanOrEqualTo(20);
    }

    private Snapshot snapshot() {
        return new Snapshot(
                users.count(), courts.count(), reservations.count(), payments.count(), reviews.count(),
                notifications.count(), activities.count(), posts.count(), comments.count(), likes.count(), enrollments.count()
        );
    }

    private record Snapshot(
            long users,
            long courts,
            long reservations,
            long payments,
            long reviews,
            long notifications,
            long activities,
            long posts,
            long comments,
            long likes,
            long enrollments
    ) {
    }
}
