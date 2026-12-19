package com.rento.platform.dealer.dealermanagement.repository;

import com.rento.platform.dealer.dealermanagement.domain.DealerApplication;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationDetails;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationReview;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationReviewDecision;
import com.rento.platform.dealer.dealermanagement.domain.DealerApplicationStatus;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class DealerApplicationRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public DealerApplicationRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(DealerApplication application) {
        jdbc.update("""
                INSERT INTO dealer_application (
                    id, applicant_subject, business_name, legal_name, contact_name, email, phone_e164,
                    address_line1, address_line2, address_city, address_district, address_state,
                    address_postal_code, address_country_code, address_latitude, address_longitude,
                    branch_name, status, version, created_at, updated_at
                ) VALUES (
                    :id, :applicantSubject, :businessName, :legalName, :contactName, :email, :phone,
                    :line1, :line2, :city, :district, :state, :postalCode, :countryCode,
                    :latitude, :longitude, :branchName, :status, :version, :createdAt, :updatedAt
                )
                """, applicationParams(application));
    }

    public Optional<DealerApplication> findById(UUID id) {
        List<DealerApplication> found = jdbc.query(
                "SELECT * FROM dealer_application WHERE id = :id",
                Map.of("id", id), this::mapApplication);
        return found.stream().findFirst().map(this::attachReviewHistory);
    }

    public Optional<DealerApplication> findLatestForApplicant(String applicantSubject) {
        List<DealerApplication> found = jdbc.query("""
                SELECT * FROM dealer_application
                WHERE applicant_subject = :subject
                ORDER BY created_at DESC, id DESC
                LIMIT 1
                """, Map.of("subject", applicantSubject), this::mapApplication);
        return found.stream().findFirst().map(this::attachReviewHistory);
    }

    public DealerApplicationPageData list(DealerApplicationStatus status, String search, int page, int size) {
        String normalizedSearch = search == null || search.isBlank() ? null : "%" + search.toLowerCase() + "%";
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        MapSqlParameterSource params = new MapSqlParameterSource();
        if (status != null) {
            where.append(" AND status = :status");
            params.addValue("status", status.name());
        }
        if (normalizedSearch != null) {
            where.append(" AND (LOWER(business_name) LIKE :search OR LOWER(email) LIKE :search)");
            params.addValue("search", normalizedSearch);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM dealer_application" + where, params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<DealerApplication> items = jdbc.query("""
                SELECT * FROM dealer_application
                """ + where + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, this::mapApplication).stream().map(this::attachReviewHistory).toList();
        long totalItems = total == null ? 0 : total;
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);
        return new DealerApplicationPageData(items, totalItems, totalPages);
    }

    public void update(DealerApplication application, int expectedVersion, DealerApplicationReview newReview) {
        int updated = jdbc.update("""
                UPDATE dealer_application SET
                    business_name = :businessName,
                    legal_name = :legalName,
                    contact_name = :contactName,
                    email = :email,
                    phone_e164 = :phone,
                    address_line1 = :line1,
                    address_line2 = :line2,
                    address_city = :city,
                    address_district = :district,
                    address_state = :state,
                    address_postal_code = :postalCode,
                    address_country_code = :countryCode,
                    address_latitude = :latitude,
                    address_longitude = :longitude,
                    branch_name = :branchName,
                    status = :status,
                    version = :version,
                    updated_at = :updatedAt
                WHERE id = :id AND version = :expectedVersion
                """, applicationParams(application).addValue("expectedVersion", expectedVersion));
        if (updated != 1) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH",
                    "The application changed since it was last read.");
        }
        if (newReview != null) {
            insertReview(application.id(), newReview);
        }
    }

    public Optional<UUID> claimIdempotency(String actorSubject, String operation, String key,
                                            String requestHash, UUID resourceId, Instant now) {
        int inserted = jdbc.update("""
                INSERT INTO dealer_idempotency_record (
                    actor_subject, operation, idempotency_key, request_sha256, resource_id, created_at
                ) VALUES (:actor, :operation, :key, :hash, :resourceId, :createdAt)
                ON CONFLICT DO NOTHING
                """, new MapSqlParameterSource()
                .addValue("actor", actorSubject)
                .addValue("operation", operation)
                .addValue("key", key)
                .addValue("hash", requestHash)
                .addValue("resourceId", resourceId)
                .addValue("createdAt", Timestamp.from(now)));
        if (inserted == 1) {
            return Optional.empty();
        }

        List<IdempotencyRecord> records = jdbc.query("""
                SELECT request_sha256, resource_id FROM dealer_idempotency_record
                WHERE actor_subject = :actor AND operation = :operation AND idempotency_key = :key
                """, Map.of("actor", actorSubject, "operation", operation, "key", key),
                (rs, rowNum) -> new IdempotencyRecord(rs.getString("request_sha256"), rs.getObject("resource_id", UUID.class)));
        IdempotencyRecord prior = records.stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Idempotency record disappeared during request."));
        if (!prior.requestHash().equals(requestHash)) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                    "The idempotency key was already used with a different request.");
        }
        return Optional.of(prior.resourceId());
    }

    private void insertReview(UUID applicationId, DealerApplicationReview review) {
        jdbc.update("""
                INSERT INTO dealer_application_review (id, application_id, reviewer_subject, decision, reason, occurred_at)
                VALUES (:id, :applicationId, :reviewer, :decision, :reason, :occurredAt)
                """, new MapSqlParameterSource()
                .addValue("id", review.id())
                .addValue("applicationId", applicationId)
                .addValue("reviewer", review.reviewerSubject())
                .addValue("decision", review.decision().name())
                .addValue("reason", review.reason())
                .addValue("occurredAt", Timestamp.from(review.occurredAt())));
        for (int index = 0; index < review.requestedChanges().size(); index++) {
            jdbc.update("""
                    INSERT INTO dealer_application_requested_change (review_id, position, requested_change)
                    VALUES (:reviewId, :position, :requestedChange)
                    """, Map.of("reviewId", review.id(), "position", index,
                    "requestedChange", review.requestedChanges().get(index)));
        }
    }

    private DealerApplication attachReviewHistory(DealerApplication application) {
        List<DealerApplicationReview> reviews = jdbc.query("""
                SELECT id, reviewer_subject, decision, reason, occurred_at
                FROM dealer_application_review
                WHERE application_id = :applicationId
                ORDER BY occurred_at, id
                """, Map.of("applicationId", application.id()), (rs, rowNum) -> mapReview(rs));
        List<DealerApplicationReview> withChanges = new ArrayList<>(reviews.size());
        for (DealerApplicationReview review : reviews) {
            List<String> changes = jdbc.query("""
                    SELECT requested_change FROM dealer_application_requested_change
                    WHERE review_id = :reviewId ORDER BY position
                    """, Map.of("reviewId", review.id()), (rs, rowNum) -> rs.getString("requested_change"));
            withChanges.add(new DealerApplicationReview(review.id(), review.reviewerSubject(), review.decision(),
                    review.reason(), changes, review.occurredAt()));
        }
        return new DealerApplication(application.id(), application.applicantSubject(), application.details(),
                application.status(), application.version(), application.createdAt(), application.updatedAt(), withChanges);
    }

    private DealerApplicationReview mapReview(ResultSet rs) throws SQLException {
        return new DealerApplicationReview(rs.getObject("id", UUID.class), rs.getString("reviewer_subject"),
                DealerApplicationReviewDecision.valueOf(rs.getString("decision")), rs.getString("reason"),
                List.of(), rs.getTimestamp("occurred_at").toInstant());
    }

    private DealerApplication mapApplication(ResultSet rs, int rowNum) throws SQLException {
        DealerApplicationDetails.Address address = new DealerApplicationDetails.Address(
                rs.getString("address_line1"), rs.getString("address_line2"), rs.getString("address_city"),
                rs.getString("address_district"), rs.getString("address_state"), rs.getString("address_postal_code"),
                rs.getString("address_country_code").trim(), rs.getBigDecimal("address_latitude"),
                rs.getBigDecimal("address_longitude"));
        DealerApplicationDetails details = new DealerApplicationDetails(rs.getString("business_name"),
                rs.getString("legal_name"), rs.getString("contact_name"), rs.getString("email"),
                rs.getString("phone_e164"), address, rs.getString("branch_name"));
        return new DealerApplication(rs.getObject("id", UUID.class), rs.getString("applicant_subject"), details,
                DealerApplicationStatus.valueOf(rs.getString("status")), rs.getInt("version"),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(), List.of());
    }

    private MapSqlParameterSource applicationParams(DealerApplication application) {
        DealerApplicationDetails details = application.details();
        DealerApplicationDetails.Address address = details.address();
        return new MapSqlParameterSource()
                .addValue("id", application.id())
                .addValue("applicantSubject", application.applicantSubject())
                .addValue("businessName", details.businessName())
                .addValue("legalName", details.legalName())
                .addValue("contactName", details.contactName())
                .addValue("email", details.email())
                .addValue("phone", details.phone())
                .addValue("line1", address.line1())
                .addValue("line2", address.line2())
                .addValue("city", address.city())
                .addValue("district", address.district())
                .addValue("state", address.state())
                .addValue("postalCode", address.postalCode())
                .addValue("countryCode", address.countryCode())
                .addValue("latitude", address.latitude())
                .addValue("longitude", address.longitude())
                .addValue("branchName", details.branchName())
                .addValue("status", application.status().name())
                .addValue("version", application.version())
                .addValue("createdAt", Timestamp.from(application.createdAt()))
                .addValue("updatedAt", Timestamp.from(application.updatedAt()));
    }

    public record DealerApplicationPageData(List<DealerApplication> items, long totalItems, int totalPages) {
    }

    private record IdempotencyRecord(String requestHash, UUID resourceId) {
    }
}
