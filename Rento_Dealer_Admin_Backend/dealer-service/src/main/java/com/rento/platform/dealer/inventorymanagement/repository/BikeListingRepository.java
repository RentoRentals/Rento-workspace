package com.rento.platform.dealer.inventorymanagement.repository;

import com.rento.platform.dealer.inventorymanagement.domain.BikeListing;
import com.rento.platform.dealer.inventorymanagement.domain.BikeStatus;
import com.rento.platform.foundation.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class BikeListingRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public BikeListingRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public BikeListing createIdempotently(BikeListing listing, String key, String requestHash) {
        jdbc.update("""
                INSERT INTO bike_listing (
                    id, dealer_id, owner_subject, category_id, branch_id, registration_number, manufacture_year,
                    fuel_type, transmission, hourly_rate, daily_rate, currency, advance_type, advance_value,
                    status, version, created_at, updated_at
                ) VALUES (
                    :id, :dealerId, :owner, :categoryId, :branchId, :registrationNumber, :manufactureYear,
                    :fuelType, :transmission, :hourlyRate, :dailyRate, :currency, :advanceType, :advanceValue,
                    :status, :version, :createdAt, :updatedAt
                )
                """, bikeParams(listing));
        insertRevision(listing);

        int claimed = jdbc.update("""
                INSERT INTO fleet_idempotency_record (
                    actor_subject, operation, idempotency_key, request_sha256, bike_id, created_at
                ) VALUES (:actor, 'create-bike', :key, :hash, :bikeId, :createdAt)
                ON CONFLICT DO NOTHING
                """, new MapSqlParameterSource()
                .addValue("actor", listing.ownerSubject())
                .addValue("key", key)
                .addValue("hash", requestHash)
                .addValue("bikeId", listing.id())
                .addValue("createdAt", Timestamp.from(listing.createdAt())));
        if (claimed == 1) {
            return listing;
        }

        List<IdempotencyRecord> records = jdbc.query("""
                SELECT request_sha256, bike_id FROM fleet_idempotency_record
                WHERE actor_subject = :actor AND operation = 'create-bike' AND idempotency_key = :key
                """, Map.of("actor", listing.ownerSubject(), "key", key),
                (rs, rowNum) -> new IdempotencyRecord(rs.getString("request_sha256"),
                        rs.getObject("bike_id", UUID.class)));
        IdempotencyRecord prior = records.stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Fleet idempotency record disappeared during request."));
        if (!prior.requestHash().equals(requestHash)) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED",
                    "The idempotency key was already used with a different request.");
        }
        jdbc.update("DELETE FROM bike_listing WHERE id = :id", Map.of("id", listing.id()));
        return findByIdAndOwner(prior.bikeId(), listing.dealerId(), listing.ownerSubject()).orElseThrow(() ->
                new IllegalStateException("The bike listing referenced by an idempotency record was not found."));
    }

    public Optional<BikeListing> findByIdAndOwner(UUID id, UUID dealerId, String ownerSubject) {
        List<BikeListing> found = jdbc.query("""
                SELECT * FROM bike_listing WHERE id = :id AND dealer_id = :dealerId AND owner_subject = :owner
                """, Map.of("id", id, "dealerId", dealerId, "owner", ownerSubject), this::map);
        return found.stream().findFirst();
    }

    public BikeListingPageData list(UUID dealerId, String ownerSubject, BikeStatus status, UUID categoryId,
                                    int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE dealer_id = :dealerId AND owner_subject = :owner");
        MapSqlParameterSource params = new MapSqlParameterSource().addValue("dealerId", dealerId)
                .addValue("owner", ownerSubject);
        if (status != null) {
            where.append(" AND status = :status");
            params.addValue("status", status.name());
        }
        if (categoryId != null) {
            where.append(" AND category_id = :categoryId");
            params.addValue("categoryId", categoryId);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM bike_listing" + where, params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<BikeListing> items = jdbc.query("SELECT * FROM bike_listing" + where
                        + " ORDER BY created_at DESC, id DESC LIMIT :limit OFFSET :offset",
                params, this::map);
        long totalItems = total == null ? 0 : total;
        int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);
        return new BikeListingPageData(items, totalItems, totalPages);
    }

    public void update(BikeListing listing, int expectedVersion) {
        int updated = jdbc.update("""
                UPDATE bike_listing SET category_id = :categoryId, branch_id = :branchId,
                    registration_number = :registrationNumber, manufacture_year = :manufactureYear,
                    fuel_type = :fuelType, transmission = :transmission, hourly_rate = :hourlyRate,
                    daily_rate = :dailyRate, currency = :currency, advance_type = :advanceType,
                    advance_value = :advanceValue, version = :version, updated_at = :updatedAt
                WHERE id = :id AND dealer_id = :dealerId AND owner_subject = :owner
                    AND status = 'DRAFT' AND version = :expectedVersion
                """, bikeParams(listing).addValue("expectedVersion", expectedVersion));
        if (updated != 1) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH",
                    "The bike listing changed since it was last read.");
        }
        insertRevision(listing);
    }

    private void insertRevision(BikeListing listing) {
        jdbc.update("""
                INSERT INTO bike_listing_revision (
                    id, bike_listing_id, version, category_id, branch_id, registration_number,
                    manufacture_year, fuel_type, transmission, hourly_rate, daily_rate, currency,
                    advance_type, advance_value, recorded_at
                ) VALUES (
                    :revisionId, :id, :version, :categoryId, :branchId, :registrationNumber,
                    :manufactureYear, :fuelType, :transmission, :hourlyRate, :dailyRate, :currency,
                    :advanceType, :advanceValue, :updatedAt
                )
                """, bikeParams(listing).addValue("revisionId", UUID.randomUUID()));
    }

    private MapSqlParameterSource bikeParams(BikeListing listing) {
        return new MapSqlParameterSource()
                .addValue("id", listing.id())
                .addValue("dealerId", listing.dealerId())
                .addValue("owner", listing.ownerSubject())
                .addValue("categoryId", listing.categoryId())
                .addValue("branchId", listing.branchId())
                .addValue("registrationNumber", listing.registrationNumber())
                .addValue("manufactureYear", listing.manufactureYear())
                .addValue("fuelType", listing.fuelType())
                .addValue("transmission", listing.transmission())
                .addValue("hourlyRate", listing.hourlyRate())
                .addValue("dailyRate", listing.dailyRate())
                .addValue("currency", listing.currency())
                .addValue("advanceType", listing.advanceType())
                .addValue("advanceValue", listing.advanceValue())
                .addValue("status", listing.status().name())
                .addValue("version", listing.version())
                .addValue("createdAt", Timestamp.from(listing.createdAt()))
                .addValue("updatedAt", Timestamp.from(listing.updatedAt()));
    }

    private BikeListing map(ResultSet rs, int rowNum) throws SQLException {
        return new BikeListing(rs.getObject("id", UUID.class), rs.getObject("dealer_id", UUID.class),
                rs.getString("owner_subject"),
                rs.getObject("category_id", UUID.class), rs.getObject("branch_id", UUID.class),
                rs.getString("registration_number"), (Integer) rs.getObject("manufacture_year"),
                rs.getString("fuel_type"), rs.getString("transmission"), rs.getBigDecimal("hourly_rate"),
                rs.getBigDecimal("daily_rate"), rs.getString("currency").trim(), rs.getString("advance_type"),
                rs.getBigDecimal("advance_value"), BikeStatus.valueOf(rs.getString("status")), rs.getInt("version"),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant());
    }

    private record IdempotencyRecord(String requestHash, UUID bikeId) {
    }

    public record BikeListingPageData(List<BikeListing> items, long totalItems, int totalPages) {
    }
}
