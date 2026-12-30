package com.biolog.biologserver.moderation.repository;

import com.biolog.biologserver.moderation.domain.ModerationTargetType;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class ModerationTargetRepository {
    private final JdbcTemplate jdbc;

    public ModerationTargetRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }
    public record ProfileValue(String value) {}

    public boolean existsActiveContent(ModerationTargetType type, UUID id) {
        String table = switch (type) {
            case OBSERVATION -> "observations";
            case IDENTIFICATION_OPINION -> "community_identification_opinions";
            default -> throw new IllegalArgumentException("콘텐츠 신고 대상이 아닙니다.");
        };
        Integer count = jdbc.queryForObject("select count(*) from " + table + " where id = ? and deleted_at is null", Integer.class, id);
        return count != null && count > 0;
    }

    public Optional<ProfileValue> findActiveProfileValue(ModerationTargetType type, int userId) {
        String column = switch (type) {
            case PROFILE_NICKNAME -> "nickname";
            case PROFILE_PHOTO -> "profile_photo_path";
            default -> throw new IllegalArgumentException("프로필 신고 대상이 아닙니다.");
        };
        return jdbc.query("select " + column + " from users where id = ? and deleted_at is null",
                (rs, row) -> new ProfileValue(rs.getString(1)), userId).stream().findFirst();
    }
}
