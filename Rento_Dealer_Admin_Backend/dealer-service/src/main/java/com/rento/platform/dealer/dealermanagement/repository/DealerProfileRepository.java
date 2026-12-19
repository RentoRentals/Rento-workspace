package com.rento.platform.dealer.dealermanagement.repository;

import com.rento.platform.dealer.dealermanagement.domain.DealerBranch;
import com.rento.platform.dealer.dealermanagement.domain.DealerProfile;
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
public class DealerProfileRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public DealerProfileRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<DealerProfile> findActiveBySubject(String subject) {
        List<DealerProfile> found = jdbc.query("""
                SELECT * FROM dealer
                WHERE primary_user_subject = :subject AND status = 'ACTIVE'
                """, Map.of("subject", subject), this::mapProfile);
        return found.stream().findFirst();
    }

    public Optional<DealerProfile> findBySubject(String subject) {
        List<DealerProfile> found = jdbc.query("""
                SELECT * FROM dealer WHERE primary_user_subject = :subject
                """, Map.of("subject", subject), this::mapProfile);
        return found.stream().findFirst();
    }

    public void updateProfile(DealerProfile profile, int expectedVersion) {
        int updated = jdbc.update("""
                UPDATE dealer SET display_name = :displayName, phone_e164 = :phone, email = :email,
                    updated_at = :updatedAt, version = :version
                WHERE id = :id AND version = :expectedVersion AND status = 'ACTIVE'
                """, new MapSqlParameterSource()
                .addValue("displayName", profile.displayName())
                .addValue("phone", profile.phone())
                .addValue("email", profile.email())
                .addValue("updatedAt", Timestamp.from(profile.updatedAt()))
                .addValue("version", profile.version())
                .addValue("id", profile.id())
                .addValue("expectedVersion", expectedVersion));
        if (updated != 1) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH",
                    "The dealer profile changed since it was last read.");
        }
    }

    public Optional<DealerBranch> findBranch(UUID dealerId) {
        List<DealerBranch> found = jdbc.query("""
                SELECT * FROM dealer_branch WHERE dealer_id = :dealerId
                """, Map.of("dealerId", dealerId), this::mapBranch);
        return found.stream().findFirst();
    }

    public void insertBranch(DealerBranch branch) {
        jdbc.update("""
                INSERT INTO dealer_branch (
                    id, dealer_id, name, address_line1, address_line2, address_city, address_district,
                    address_state, address_postal_code, address_country_code, address_latitude,
                    address_longitude, phone_e164, timezone, created_at, updated_at, version
                ) VALUES (
                    :id, :dealerId, :name, :line1, :line2, :city, :district, :state, :postalCode,
                    :countryCode, :latitude, :longitude, :phone, :timezone, :createdAt, :updatedAt, :version
                )
                """, branchParams(branch));
    }

    public void updateBranch(DealerBranch branch, int expectedVersion) {
        int updated = jdbc.update("""
                UPDATE dealer_branch SET
                    name = :name, address_line1 = :line1, address_line2 = :line2,
                    address_city = :city, address_district = :district, address_state = :state,
                    address_postal_code = :postalCode, address_country_code = :countryCode,
                    address_latitude = :latitude, address_longitude = :longitude, phone_e164 = :phone,
                    timezone = :timezone, updated_at = :updatedAt, version = :version
                WHERE id = :id AND dealer_id = :dealerId AND version = :expectedVersion
                """, branchParams(branch).addValue("expectedVersion", expectedVersion));
        if (updated != 1) {
            throw new ApiException(HttpStatus.PRECONDITION_FAILED, "VERSION_MISMATCH",
                    "The branch changed since it was last read.");
        }
    }

    private MapSqlParameterSource branchParams(DealerBranch branch) {
        return new MapSqlParameterSource()
                .addValue("id", branch.id())
                .addValue("dealerId", branch.dealerId())
                .addValue("name", branch.name())
                .addValue("line1", branch.addressLine1())
                .addValue("line2", branch.addressLine2())
                .addValue("city", branch.city())
                .addValue("district", branch.district())
                .addValue("state", branch.state())
                .addValue("postalCode", branch.postalCode())
                .addValue("countryCode", branch.countryCode())
                .addValue("latitude", branch.latitude())
                .addValue("longitude", branch.longitude())
                .addValue("phone", branch.phone())
                .addValue("timezone", branch.timezone())
                .addValue("createdAt", Timestamp.from(branch.createdAt()))
                .addValue("updatedAt", Timestamp.from(branch.updatedAt()))
                .addValue("version", branch.version());
    }

    private DealerProfile mapProfile(ResultSet rs, int rowNum) throws SQLException {
        return new DealerProfile(rs.getObject("id", UUID.class), rs.getObject("application_id", UUID.class),
                rs.getString("primary_user_subject"), rs.getString("display_name"), rs.getString("phone_e164"),
                rs.getString("email"), rs.getString("status"), rs.getTimestamp("activated_at").toInstant(),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(),
                rs.getInt("version"));
    }

    private DealerBranch mapBranch(ResultSet rs, int rowNum) throws SQLException {
        return new DealerBranch(rs.getObject("id", UUID.class), rs.getObject("dealer_id", UUID.class),
                rs.getString("name"), rs.getString("address_line1"), rs.getString("address_line2"),
                rs.getString("address_city"), rs.getString("address_district"), rs.getString("address_state"),
                rs.getString("address_postal_code"), rs.getString("address_country_code").trim(),
                rs.getBigDecimal("address_latitude"), rs.getBigDecimal("address_longitude"),
                rs.getString("phone_e164"), rs.getString("timezone"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(), rs.getInt("version"));
    }
}
