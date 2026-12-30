package com.biolog.biologserver.catalog.repository;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import javax.sql.DataSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

@Repository
public class PublicCatalogRepository {
    private static final String SPECIES_AGGREGATE_QUERY = """
            with public_observations as (
                select
                    o.id,
                    o.selected_korean_name as korean_name,
                    o.selected_english_name as english_name,
                    o.selected_scientific_name_without_author as scientific_name,
                    lower(trim(o.selected_scientific_name_without_author))
                        as normalized_scientific_name,
                    o.captured_at
                from observations o
                where o.deleted_at is null
                  and o.moderation_hidden_at is null
                  and o.is_invisible = false
            ),
            species_totals as (
                select
                    p.normalized_scientific_name,
                    count(*) as observation_count,
                    min(p.captured_at) as first_observed_at,
                    max(p.captured_at) as last_observed_at
                from public_observations p
                group by p.normalized_scientific_name
            ),
            latest_observations as (
                select
                    p.*,
                    row_number() over (
                        partition by p.normalized_scientific_name
                        order by p.captured_at desc, cast(p.id as varchar(36)) desc
                    ) as species_rank
                from public_observations p
            )
            select
                latest.korean_name,
                latest.english_name,
                coalesce(
                    nullif(trim(latest.korean_name), ''),
                    nullif(trim(latest.english_name), ''),
                    latest.scientific_name
                ) as species_name,
                latest.scientific_name,
                latest.normalized_scientific_name,
                totals.observation_count,
                totals.first_observed_at,
                totals.last_observed_at,
                photo.s3_object_key as representative_photo_key
                , latest.id as representative_observation_id
            from latest_observations latest
            join species_totals totals
              on totals.normalized_scientific_name = latest.normalized_scientific_name
            left join observation_photos photo
              on photo.observation_id = latest.id
             and photo.image_index = 0
            where latest.species_rank = 1
            """;

    private static final String SPECIES_OBSERVATIONS_QUERY = """
            select
                o.id as observation_id,
                o.captured_at,
                p.s3_object_key as photo_key
            from observations o
            left join observation_photos p
              on p.observation_id = o.id
             and p.image_index = 0
            where o.deleted_at is null
              and o.moderation_hidden_at is null
              and o.is_invisible = false
              and lower(trim(o.selected_scientific_name_without_author))
                    = :normalizedScientificName
              and (
                    :hasCursor = false
                    or o.captured_at < :cursorCapturedAt
                    or (
                        o.captured_at = :cursorCapturedAt
                        and cast(o.id as varchar(36)) < :cursorObservationId
                    )
              )
            order by o.captured_at desc, cast(o.id as varchar(36)) desc
            limit :pageSize
            """;

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public PublicCatalogRepository(DataSource dataSource) {
        this.jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
    }

    public List<PublicCatalogSpeciesRow> findAllSpecies() {
        return jdbcTemplate.query(
                SPECIES_AGGREGATE_QUERY,
                new MapSqlParameterSource(),
                (resultSet, rowNumber) -> toSpeciesRow(resultSet)
        );
    }

    public List<PublicCatalogObservationRow> findSpeciesObservations(
            String normalizedScientificName,
            Instant cursorCapturedAt,
            UUID cursorObservationId,
            int pageSize
    ) {
        boolean hasCursor = cursorCapturedAt != null && cursorObservationId != null;
        MapSqlParameterSource parameters = new MapSqlParameterSource()
                .addValue("normalizedScientificName", normalizedScientificName, Types.VARCHAR)
                .addValue("hasCursor", hasCursor, Types.BOOLEAN)
                .addValue(
                        "cursorCapturedAt",
                        hasCursor ? cursorCapturedAt.atOffset(ZoneOffset.UTC) : null,
                        Types.TIMESTAMP_WITH_TIMEZONE
                )
                .addValue(
                        "cursorObservationId",
                        hasCursor ? cursorObservationId.toString() : null,
                        Types.VARCHAR
                )
                .addValue("pageSize", pageSize, Types.INTEGER);
        return jdbcTemplate.query(
                SPECIES_OBSERVATIONS_QUERY,
                parameters,
                (resultSet, rowNumber) -> toObservationRow(resultSet)
        );
    }

    private static PublicCatalogSpeciesRow toSpeciesRow(ResultSet resultSet)
            throws SQLException {
        return new PublicCatalogSpeciesRow(
                resultSet.getString("korean_name"),
                resultSet.getString("english_name"),
                resultSet.getString("species_name"),
                resultSet.getString("scientific_name"),
                resultSet.getString("normalized_scientific_name"),
                resultSet.getLong("observation_count"),
                resultSet.getTimestamp("first_observed_at").toInstant(),
                resultSet.getTimestamp("last_observed_at").toInstant(),
                resultSet.getString("representative_photo_key"),
                resultSet.getObject("representative_observation_id", UUID.class)
        );
    }

    private static PublicCatalogObservationRow toObservationRow(
            ResultSet resultSet
    ) throws SQLException {
        return new PublicCatalogObservationRow(
                resultSet.getObject("observation_id", UUID.class),
                resultSet.getTimestamp("captured_at").toInstant(),
                resultSet.getString("photo_key")
        );
    }
}
