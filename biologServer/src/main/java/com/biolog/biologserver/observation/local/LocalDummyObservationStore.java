package com.biolog.biologserver.observation.local;


import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@Profile("local")
class LocalDummyObservationStore {
    private static final String DUMMY_NICKNAME = "__local_dummy__";
    private static final String DUMMY_RECOVERY_EMAIL = "local-dummy@localhost.invalid";
    private static final String IDEMPOTENCY_KEY_PREFIX = "local-dummy-v2-";

    private static final String INSERT_OBSERVATIONS_SQL = """
            with generated as (
                select
                    sequence_number,
                    md5('biolog-local-dummy-v2-' || sequence_number) as digest
                from generate_series(?::bigint, ?::bigint)
                    as generated_sequence(sequence_number)
            ), prepared as (
                select
                    sequence_number,
                    (
                        substr(digest, 1, 8) || '-' ||
                        substr(digest, 9, 4) || '-' ||
                        substr(digest, 13, 4) || '-' ||
                        substr(digest, 17, 4) || '-' ||
                        substr(digest, 21, 12)
                    )::uuid as generated_id,
                    (('x' || substr(digest, 1, 8))::bit(32)::bigint)
                        / 4294967295.0 as random_a,
                    (('x' || substr(digest, 9, 8))::bit(32)::bigint)
                        / 4294967295.0 as random_b
                from generated
            )
            insert into observations (
                id,
                user_id,
                idempotency_key,
                identification_id,
                selected_candidate_index,
                identification_provider,
                selected_scientific_name,
                selected_scientific_name_without_author,
                selected_korean_name,
                selected_english_name,
                latitude,
                longitude,
                accuracy_meters,
                captured_at,
                location_measured_at,
                created_at,
                updated_at,
                is_invisible,
                deleted_at
            )
            select
                generated_id,
                ?::integer,
                'local-dummy-v2-' || lpad(sequence_number::text, 10, '0'),
                generated_id,
                0,
                'PLANTNET',
                case sequence_number % 6
                    when 0 then 'Taraxacum officinale F.H.Wigg.'
                    when 1 then 'Viola mandshurica W.Becker'
                    when 2 then 'Rhododendron mucronulatum Turcz.'
                    when 3 then 'Forsythia koreana (Rehder) Nakai'
                    when 4 then 'Acer palmatum Thunb.'
                    else 'Camellia japonica L.'
                end,
                case sequence_number % 6
                    when 0 then 'Taraxacum officinale'
                    when 1 then 'Viola mandshurica'
                    when 2 then 'Rhododendron mucronulatum'
                    when 3 then 'Forsythia koreana'
                    when 4 then 'Acer palmatum'
                    else 'Camellia japonica'
                end,
                case
                    when sequence_number % 10 = 0 then null
                    else case sequence_number % 6
                        when 0 then '민들레'
                        when 1 then '제비꽃'
                        when 2 then '진달래'
                        when 3 then '개나리'
                        when 4 then '단풍나무'
                        else '동백나무'
                    end
                end,
                case sequence_number % 6
                    when 0 then 'Common dandelion'
                    when 1 then 'Manchurian violet'
                    when 2 then 'Korean rhododendron'
                    when 3 then 'Korean forsythia'
                    when 4 then 'Japanese maple'
                    else 'Japanese camellia'
                end,
                case
                    when sequence_number % 100 < 60 then 37.5665 + (random_a - 0.5) * 0.02
                    when sequence_number % 100 < 80 then 35.1796 + (random_a - 0.5) * 0.04
                    when sequence_number % 100 < 95 then 33.2 + random_a * 5.3
                    else case sequence_number % 4
                        when 0 then 33.4996 + (random_a - 0.5) * 0.08
                        when 1 then 38.2070 + (random_a - 0.5) * 0.08
                        when 2 then 34.8118 + (random_a - 0.5) * 0.08
                        else 37.4845 + (random_a - 0.5) * 0.04
                    end
                end,
                case
                    when sequence_number % 100 < 60 then 126.9780 + (random_b - 0.5) * 0.02
                    when sequence_number % 100 < 80 then 129.0756 + (random_b - 0.5) * 0.04
                    when sequence_number % 100 < 95 then 126.0 + random_b * 3.5
                    else case sequence_number % 4
                        when 0 then 126.5312 + (random_b - 0.5) * 0.08
                        when 1 then 128.5918 + (random_b - 0.5) * 0.08
                        when 2 then 126.3922 + (random_b - 0.5) * 0.08
                        else 130.9057 + (random_b - 0.5) * 0.04
                    end
                end,
                5.0 + sequence_number % 20,
                timestamptz '2026-01-01 00:00:00+00'
                    + (sequence_number % 31536000) * interval '1 second',
                timestamptz '2026-01-01 00:00:00+00'
                    + (sequence_number % 31536000) * interval '1 second',
                timestamptz '2026-01-01 00:00:00+00'
                    + (sequence_number % 31536000) * interval '1 second',
                timestamptz '2026-01-01 00:00:00+00'
                    + (sequence_number % 31536000) * interval '1 second',
                false,
                null
            from prepared
            """;

    private final JdbcTemplate jdbcTemplate;

    LocalDummyObservationStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    boolean isPostgreSql() {
        Boolean result = jdbcTemplate.execute((ConnectionCallback<Boolean>) connection ->
                "PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())
        );
        return Boolean.TRUE.equals(result);
    }

    void acquireTransactionLock() {
        jdbcTemplate.execute("select pg_advisory_xact_lock(62710420260817)");
    }

    int findOrCreateDummyUserId() {
        Integer userId = jdbcTemplate.queryForObject("""
                insert into users (
                    email,
                    password,
                    recovery_email,
                    recovery_email_verified_at,
                    nickname,
                    status,
                    created_at,
                    updated_at,
                    deleted_at
                )
                values (
                    null,
                    null,
                    ?,
                    localtimestamp,
                    ?,
                    1,
                    localtimestamp,
                    localtimestamp,
                    null
                )
                on conflict (nickname) do update set
                    recovery_email = excluded.recovery_email,
                    recovery_email_verified_at = excluded.recovery_email_verified_at,
                    nickname = excluded.nickname
                returning id
                """, Integer.class, DUMMY_RECOVERY_EMAIL, DUMMY_NICKNAME);
        if (userId == null) {
            throw new IllegalStateException("로컬 더미 사용자를 생성하지 못했습니다.");
        }
        return userId;
    }

    DummyObservationState findState(int userId) {
        return jdbcTemplate.queryForObject("""
                select
                    count(*) as observation_count,
                    coalesce(max(substring(idempotency_key from ?)::bigint), 0) as maximum_sequence
                from observations
                where user_id = ?
                  and idempotency_key like ?
                """, (resultSet, rowNumber) -> new DummyObservationState(
                        resultSet.getLong("observation_count"),
                        resultSet.getLong("maximum_sequence")
                ), IDEMPOTENCY_KEY_PREFIX.length() + 1, userId, IDEMPOTENCY_KEY_PREFIX + "%");
    }

    int insertObservations(int userId, long firstSequence, long lastSequence) {
        return jdbcTemplate.update(
                INSERT_OBSERVATIONS_SQL,
                firstSequence,
                lastSequence,
                userId
        );
    }

    int deleteHighestSequenceObservations(int userId, long count) {
        return jdbcTemplate.update("""
                delete from observations
                where id in (
                    select id
                    from observations
                    where user_id = ?
                      and idempotency_key like ?
                    order by idempotency_key desc
                    limit ?
                )
                """, userId, IDEMPOTENCY_KEY_PREFIX + "%", count);
    }

    void analyzeObservations() {
        jdbcTemplate.execute("analyze observations");
    }

    record DummyObservationState(long count, long maximumSequence) {
    }
}
