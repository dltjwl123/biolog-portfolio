package com.biolog.biologserver.observation.repository;

import com.biolog.biologserver.observation.domain.Observation;
import com.biolog.biologserver.observation.domain.ObservationCandidate;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ObservationRepository extends JpaRepository<Observation, UUID> {
    Optional<Observation> findByUserIdAndIdempotencyKey(Integer userId, String idempotencyKey);

    @Query("""
            select count(observation)
            from Observation observation
            where observation.user.id = :userId
              and observation.deletedAt is null
              and observation.moderationHiddenAt is null
            """)
    long countByUserId(@Param("userId") Integer userId);

    @Query(value = """
            select
                o.id as "observationId",
                o.selected_korean_name as "koreanName",
                o.selected_english_name as "englishName",
                o.selected_scientific_name_without_author as "scientificName",
                o.captured_at as "capturedAt",
                u.id as "observerId",
                u.nickname as "observerNickname",
                p.s3_object_key as "photoKey"
            from observations o
            join users u
              on u.id = o.user_id
            left join observation_photos p
              on p.observation_id = o.id
             and p.image_index = 0
            where o.deleted_at is null
              and o.moderation_hidden_at is null
              and o.is_invisible = false
            order by o.captured_at desc, cast(o.id as varchar(36)) desc
            """, nativeQuery = true)
    List<RecentObservationProjection> findRecentPublicObservations(Pageable pageable);

    @Query("""
            select count(distinct lower(trim(observation.selectedScientificNameWithoutAuthor)))
            from Observation observation
            where observation.user.id = :userId
              and observation.deletedAt is null
              and observation.moderationHiddenAt is null
            """)
    long countDistinctSpeciesByUserId(@Param("userId") Integer userId);

    @Query(value = """
            with ranked_observations as (
                select
                    o.id,
                    o.selected_scientific_name_without_author as scientific_name,
                    max(o.selected_korean_name) over (
                        partition by o.selected_scientific_name_without_author
                    ) as korean_name,
                    max(o.selected_english_name) over (
                        partition by o.selected_scientific_name_without_author
                    ) as english_name,
                    min(o.captured_at) over (
                        partition by o.selected_scientific_name_without_author
                    ) as first_observed_at,
                    max(o.captured_at) over (
                        partition by o.selected_scientific_name_without_author
                    ) as last_observed_at,
                    count(*) over (
                        partition by o.selected_scientific_name_without_author
                    ) as observation_count,
                    sum(case when o.is_invisible then 1 else 0 end) over (
                        partition by o.selected_scientific_name_without_author
                    ) as invisible_observation_count,
                    row_number() over (
                        partition by o.selected_scientific_name_without_author
                        order by o.captured_at desc, o.id desc
                    ) as species_rank
                from observations o
                where o.user_id = :userId
                  and o.deleted_at is null
                  and o.moderation_hidden_at is null
                  and (o.is_invisible = false or o.user_id = :viewerUserId)
            )
            select
                r.korean_name as "koreanName",
                r.english_name as "englishName",
                coalesce(r.korean_name, r.english_name, r.scientific_name) as "speciesName",
                r.scientific_name as "scientificName",
                r.observation_count as "observationCount",
                r.invisible_observation_count as "invisibleObservationCount",
                r.first_observed_at as "firstObservedAt",
                r.last_observed_at as "lastObservedAt",
                p.s3_object_key as "representativePhotoKey"
            from ranked_observations r
            left join observation_photos p
              on p.observation_id = r.id
             and p.image_index = 0
            where r.species_rank = 1
              and (
                    :hasCursor = false
                    or r.last_observed_at < :cursorLastObservedAt
                    or (
                        r.last_observed_at = :cursorLastObservedAt
                        and r.scientific_name > :cursorScientificName
                    )
              )
            order by r.last_observed_at desc, r.scientific_name asc
            """, nativeQuery = true)
    List<ObservationCollectionEntryProjection> findCollectionEntries(
            @Param("userId") Integer userId,
            @Param("viewerUserId") Integer viewerUserId,
            @Param("hasCursor") boolean hasCursor,
            @Param("cursorLastObservedAt") Instant cursorLastObservedAt,
            @Param("cursorScientificName") String cursorScientificName,
            Pageable pageable
    );

    @Query(value = """
            select
                count(distinct o.selected_scientific_name_without_author) as "speciesCount",
                count(*) as "observationCount",
                coalesce(sum(case when o.is_invisible then 1 else 0 end), 0)
                    as "invisibleObservationCount"
            from observations o
            where o.user_id = :userId
              and o.deleted_at is null
              and o.moderation_hidden_at is null
              and (o.is_invisible = false or o.user_id = :viewerUserId)
            """, nativeQuery = true)
    ObservationCollectionTotalsProjection findCollectionTotals(
            @Param("userId") Integer userId,
            @Param("viewerUserId") Integer viewerUserId
    );

    @Query(value = """
            with ranked_observations as (
                select
                    o.id,
                    o.selected_scientific_name_without_author as scientific_name,
                    max(o.selected_korean_name) over (
                        partition by o.selected_scientific_name_without_author
                    ) as korean_name,
                    max(o.selected_english_name) over (
                        partition by o.selected_scientific_name_without_author
                    ) as english_name,
                    min(o.captured_at) over (
                        partition by o.selected_scientific_name_without_author
                    ) as first_observed_at,
                    max(o.captured_at) over (
                        partition by o.selected_scientific_name_without_author
                    ) as last_observed_at,
                    count(*) over (
                        partition by o.selected_scientific_name_without_author
                    ) as observation_count,
                    sum(case when o.is_invisible then 1 else 0 end) over (
                        partition by o.selected_scientific_name_without_author
                    ) as invisible_observation_count,
                    row_number() over (
                        partition by o.selected_scientific_name_without_author
                        order by o.captured_at desc, o.id desc
                    ) as species_rank
                from observations o
                where o.user_id = :userId
                  and o.deleted_at is null
                  and o.moderation_hidden_at is null
                  and (o.is_invisible = false or o.user_id = :viewerUserId)
                  and o.selected_scientific_name_without_author = :scientificName
            )
            select
                r.korean_name as "koreanName",
                r.english_name as "englishName",
                coalesce(r.korean_name, r.english_name, r.scientific_name) as "speciesName",
                r.scientific_name as "scientificName",
                r.observation_count as "observationCount",
                r.invisible_observation_count as "invisibleObservationCount",
                r.first_observed_at as "firstObservedAt",
                r.last_observed_at as "lastObservedAt",
                p.s3_object_key as "representativePhotoKey"
            from ranked_observations r
            left join observation_photos p
              on p.observation_id = r.id
             and p.image_index = 0
            where r.species_rank = 1
            """, nativeQuery = true)
    Optional<ObservationCollectionEntryProjection> findCollectionSpeciesEntry(
            @Param("userId") Integer userId,
            @Param("viewerUserId") Integer viewerUserId,
            @Param("scientificName") String scientificName
    );

    @Query(value = """
            select
                o.id as "observationId",
                o.captured_at as "capturedAt",
                p.s3_object_key as "photoKey",
                o.is_invisible as "isInvisible"
            from observations o
            left join observation_photos p
              on p.observation_id = o.id
             and p.image_index = 0
            where o.user_id = :userId
              and o.deleted_at is null
              and o.moderation_hidden_at is null
              and (o.is_invisible = false or o.user_id = :viewerUserId)
              and o.selected_scientific_name_without_author = :scientificName
              and (
                    :hasCursor = false
                    or o.captured_at < :cursorCapturedAt
                    or (
                        o.captured_at = :cursorCapturedAt
                        and cast(o.id as varchar(36)) < :cursorObservationId
                    )
              )
            order by o.captured_at desc, o.id desc
            limit :pageSize
            """, nativeQuery = true)
    List<ObservationCollectionObservationProjection> findCollectionSpeciesObservations(
            @Param("userId") Integer userId,
            @Param("viewerUserId") Integer viewerUserId,
            @Param("scientificName") String scientificName,
            @Param("hasCursor") boolean hasCursor,
            @Param("cursorCapturedAt") Instant cursorCapturedAt,
            @Param("cursorObservationId") String cursorObservationId,
            @Param("pageSize") int pageSize
    );

    @Query("""
            select new com.biolog.biologserver.observation.repository.ObservationMapPointProjection(
                o.id,
                o.selectedKoreanName,
                o.selectedEnglishName,
                o.selectedScientificNameWithoutAuthor,
                case
                    when o.isObscured = true
                        and (:currentUserId is null or o.user.id <> :currentUserId)
                    then o.obscuredLatitude
                    else o.latitude
                end,
                case
                    when o.isObscured = true
                        and (:currentUserId is null or o.user.id <> :currentUserId)
                    then o.obscuredLongitude
                    else o.longitude
                end,
                case
                    when o.isUserSelectedLocation = true
                        or (o.accuracyMeters = 0.0 and o.capturedAt = o.locationMeasuredAt)
                    then true
                    else false
                end,
                o.isObscured,
                o.capturedAt,
                o.user.id
            )
            from Observation o
            where (case
                    when o.isObscured = true
                        and (:currentUserId is null or o.user.id <> :currentUserId)
                    then o.obscuredLatitude
                    else o.latitude
                  end) between :south and :north
              and (case
                    when o.isObscured = true
                        and (:currentUserId is null or o.user.id <> :currentUserId)
                    then o.obscuredLongitude
                    else o.longitude
                  end) between :west and :east
              and o.deletedAt is null
              and o.moderationHiddenAt is null
              and (o.isInvisible = false or o.user.id = :currentUserId)
              and (
                    :queryPattern is null
                    or lower(coalesce(o.selectedKoreanName, '')) like :queryPattern escape '!'
                    or lower(coalesce(o.selectedEnglishName, '')) like :queryPattern escape '!'
                    or lower(o.selectedScientificNameWithoutAuthor) like :queryPattern escape '!'
              )
            order by o.capturedAt desc
            """)
    List<ObservationMapPointProjection> findMapPoints(
            @Param("currentUserId") Integer currentUserId,
            @Param("south") double south,
            @Param("west") double west,
            @Param("north") double north,
            @Param("east") double east,
            @Param("queryPattern") String queryPattern
    );

    @Query(value = """
            with visible_observations as (
                select
                    o.*,
                    case
                        when o.is_obscured
                            and (:currentUserId is null or o.user_id <> :currentUserId)
                        then o.obscured_latitude
                        else o.latitude
                    end as display_latitude,
                    case
                        when o.is_obscured
                            and (:currentUserId is null or o.user_id <> :currentUserId)
                        then o.obscured_longitude
                        else o.longitude
                    end as display_longitude
                from observations o
                where o.deleted_at is null
                  and o.moderation_hidden_at is null
                  and (o.is_invisible = false or o.user_id = :currentUserId)
            )
            select
                floor(((((o.display_longitude + 180.0) / 360.0) * :worldSize) / :cellSize)) as gridX,
                floor(((1.0 - (ln(
                    tan(radians(least(greatest(o.display_latitude, -85.05112878), 85.05112878)))
                    + 1.0 / cos(radians(least(greatest(o.display_latitude, -85.05112878), 85.05112878)))
                ) / pi())) / 2.0 * :worldSize) / :cellSize) as gridY,
                avg(o.display_latitude) as latitude,
                avg(o.display_longitude) as longitude,
                count(*) as "observationCount",
                min(cast(o.id as varchar(36))) as "observationId",
                min(o.selected_korean_name) as "koreanName",
                min(o.selected_english_name) as "englishName",
                min(o.selected_scientific_name_without_author) as "scientificName",
                max(o.captured_at) as "capturedAt",
                min(o.user_id) as "ownerId",
                max(case
                    when o.is_user_selected_location
                        or (o.accuracy_meters = 0.0 and o.captured_at = o.location_measured_at)
                    then 1
                    else 0
                end)
                    as "userSelectedLocation",
                max(case when o.is_obscured then 1 else 0 end) as "obscured"
            from visible_observations o
            where o.display_latitude between :south and :north
              and o.display_longitude between :west and :east
              and (
                    :queryPattern is null
                    or lower(coalesce(o.selected_korean_name, '')) like :queryPattern escape '!'
                    or lower(coalesce(o.selected_english_name, '')) like :queryPattern escape '!'
                    or lower(o.selected_scientific_name_without_author) like :queryPattern escape '!'
              )
            group by gridX, gridY
            """, nativeQuery = true)
    List<ObservationMapClusterProjection> findMapClusters(
            @Param("currentUserId") Integer currentUserId,
            @Param("south") double south,
            @Param("west") double west,
            @Param("north") double north,
            @Param("east") double east,
            @Param("worldSize") double worldSize,
            @Param("cellSize") double cellSize,
            @Param("queryPattern") String queryPattern
    );

    @EntityGraph(attributePaths = {"photos", "user"})
    @Query("select o from Observation o where o.id = :observationId")
    Optional<Observation> findDetailById(@Param("observationId") UUID observationId);

    @Query("""
            select c
            from ObservationCandidate c
            where c.observation.id = :observationId
            order by c.candidateIndex asc
            """)
    List<ObservationCandidate> findCandidatesByObservationIdOrderByCandidateIndex(
            @Param("observationId") UUID observationId
    );
}
