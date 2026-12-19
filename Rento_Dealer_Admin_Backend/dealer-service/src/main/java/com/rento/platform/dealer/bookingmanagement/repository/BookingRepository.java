package com.rento.platform.dealer.bookingmanagement.repository;

import tools.jackson.databind.ObjectMapper;
import com.rento.platform.dealer.bookingmanagement.controller.BookingRequestInput;
import com.rento.platform.dealer.bookingmanagement.controller.BookingResponse;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class BookingRepository {
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public BookingRepository(NamedParameterJdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public BookingResponse createIdempotently(BookingResponse candidate, String owner, String key, String hash, Instant now) {
        jdbc.update("""
                INSERT INTO booking_request (id, dealer_id, owner_subject, status, request_payload,
                    rejection_reason, rejected_by_subject, rejected_at, version, created_at, updated_at)
                VALUES (:id, :dealerId, :owner, 'REQUESTED', :payload, NULL, NULL, NULL, 0, :now, :now)
                """, new MapSqlParameterSource().addValue("id", candidate.id())
                .addValue("dealerId", candidate.dealerId()).addValue("owner", owner)
                .addValue("payload", toJson(candidate.request())).addValue("now", Timestamp.from(now)));
        int claimed = jdbc.update("""
                INSERT INTO booking_idempotency_record (actor_subject, operation, idempotency_key,
                    request_sha256, booking_id, created_at)
                VALUES (:actor, 'create', :key, :hash, :booking, :now)
                ON CONFLICT DO NOTHING
                """, Map.of("actor", owner, "key", key, "hash", hash,
                "booking", candidate.id(), "now", Timestamp.from(now)));
        if (claimed == 1) {
            return candidate;
        }
        Idempotency prior = findIdempotency(owner, "create", key).orElseThrow();
        if (!prior.hash().equals(hash)) {
            throw conflict("IDEMPOTENCY_KEY_REUSED", "The idempotency key was already used with a different request.");
        }
        jdbc.update("DELETE FROM booking_request WHERE id = :id", Map.of("id", candidate.id()));
        return findByIdAndOwner(prior.bookingId(), candidate.dealerId(), owner).orElseThrow();
    }

    public Optional<BookingResponse> findByIdAndOwner(UUID id, UUID dealerId, String owner) {
        List<BookingResponse> rows = jdbc.query("""
                SELECT * FROM booking_request WHERE id = :id AND dealer_id = :dealer AND owner_subject = :owner
                """, Map.of("id", id, "dealer", dealerId, "owner", owner), this::map);
        return rows.stream().findFirst();
    }

    public BookingResponse findForUpdate(UUID id, UUID dealerId, String owner) {
        List<BookingResponse> rows = jdbc.query("""
                SELECT * FROM booking_request WHERE id = :id AND dealer_id = :dealer AND owner_subject = :owner
                FOR UPDATE
                """, Map.of("id", id, "dealer", dealerId, "owner", owner), this::map);
        return rows.stream().findFirst().orElseThrow(() -> notFound());
    }

    public BookingResponse rejectIdempotently(BookingResponse current, UUID dealerId, String owner,
            String key, String hash, String reason, Instant now) {
        Optional<Idempotency> prior = findIdempotency(owner, "reject", key);
        if (prior.isPresent()) {
            if (!prior.get().hash().equals(hash) || !prior.get().bookingId().equals(current.id())) {
                throw conflict("IDEMPOTENCY_KEY_REUSED", "The idempotency key was already used for another decision.");
            }
            return current;
        }
        if (!"REQUESTED".equals(current.status())) {
            throw conflict("BOOKING_STATE_CONFLICT", "Only a requested booking can be rejected.");
        }
        jdbc.update("""
                UPDATE booking_request SET status = 'REJECTED', rejection_reason = :reason,
                    rejected_by_subject = :owner, rejected_at = :now,
                    version = version + 1, updated_at = :now
                WHERE id = :id AND dealer_id = :dealer AND owner_subject = :owner AND status = 'REQUESTED'
                """, new MapSqlParameterSource().addValue("reason", reason).addValue("now", Timestamp.from(now))
                .addValue("id", current.id()).addValue("dealer", dealerId).addValue("owner", owner));
        int claimed = jdbc.update("""
                INSERT INTO booking_idempotency_record (actor_subject, operation, idempotency_key,
                    request_sha256, booking_id, created_at)
                VALUES (:actor, 'reject', :key, :hash, :booking, :now)
                ON CONFLICT DO NOTHING
                """, Map.of("actor", owner, "key", key, "hash", hash,
                "booking", current.id(), "now", Timestamp.from(now)));
        if (claimed == 0) {
            Idempotency raced = findIdempotency(owner, "reject", key).orElseThrow();
            if (!raced.hash().equals(hash) || !raced.bookingId().equals(current.id())) {
                throw conflict("IDEMPOTENCY_KEY_REUSED", "The idempotency key was already used for another decision.");
            }
        }
        return findByIdAndOwner(current.id(), dealerId, owner).orElseThrow();
    }

    public PageData list(UUID dealerId, String owner, String status, int page, int size) {
        String filter = status == null ? "" : " AND status = :status";
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("dealer", dealerId).addValue("owner", owner);
        if (status != null) params.addValue("status", status);
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM booking_request WHERE dealer_id = :dealer AND owner_subject = :owner" + filter,
                params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<BookingResponse> rows = jdbc.query("SELECT * FROM booking_request WHERE dealer_id = :dealer AND owner_subject = :owner"
                        + filter + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset", params, this::map);
        long total = count == null ? 0 : count;
        return new PageData(rows, total, total == 0 ? 0 : (int) Math.ceil((double) total / size));
    }

    private Optional<Idempotency> findIdempotency(String actor, String operation, String key) {
        List<Idempotency> found = jdbc.query("""
                SELECT request_sha256, booking_id FROM booking_idempotency_record
                WHERE actor_subject = :actor AND operation = :operation AND idempotency_key = :key
                """, Map.of("actor", actor, "operation", operation, "key", key),
                (rs, row) -> new Idempotency(rs.getString(1), rs.getObject(2, UUID.class)));
        return found.stream().findFirst();
    }

    private BookingResponse map(ResultSet rs, int row) throws SQLException {
        try {
            return new BookingResponse(rs.getObject("id", UUID.class), rs.getObject("dealer_id", UUID.class),
                    rs.getString("status"), objectMapper.readValue(rs.getString("request_payload"), BookingRequestInput.class),
                    rs.getString("rejection_reason"), rs.getInt("version"), rs.getTimestamp("created_at").toInstant());
        } catch (RuntimeException error) {
            throw new IllegalStateException("Stored booking request could not be decoded.", error);
        }
    }

    private String toJson(BookingRequestInput input) {
        try {
            return objectMapper.writeValueAsString(input);
        } catch (RuntimeException error) {
            throw new IllegalStateException("Booking request could not be encoded.", error);
        }
    }

    private ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "The booking request was not found.");
    }

    private ApiException conflict(String code, String detail) {
        return new ApiException(HttpStatus.CONFLICT, code, detail);
    }

    private record Idempotency(String hash, UUID bookingId) { }
    public record PageData(List<BookingResponse> items, long totalItems, int totalPages) { }
}
