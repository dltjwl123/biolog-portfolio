package com.biolog.biologserver.communityidentification.repository;

import com.biolog.biologserver.communityidentification.domain.CommunityIdentificationOpinion;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CommunityIdentificationOpinionRepository
        extends JpaRepository<CommunityIdentificationOpinion, UUID> {
    @Query("""
            select (count(opinion) > 0)
            from CommunityIdentificationOpinion opinion
            where opinion.observation.id = :observationId
              and opinion.user.id = :userId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
            """)
    boolean existsByObservationIdAndUserId(
            @Param("observationId") UUID observationId,
            @Param("userId") Integer userId
    );

    @Query("""
            select count(opinion)
            from CommunityIdentificationOpinion opinion
            where opinion.user.id = :userId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
            """)
    long countByUserId(@Param("userId") Integer userId);

    @Query("""
            select count(distinct opinion.observation.id)
            from CommunityIdentificationOpinion opinion
            where opinion.user.id = :userId
              and opinion.observation.user.id <> :userId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
            """)
    long countDistinctEligibleObservationTargets(@Param("userId") Integer userId);

    @EntityGraph(attributePaths = {"user", "observation"})
    @Query("""
            select opinion
            from CommunityIdentificationOpinion opinion
            where opinion.id = :id
              and opinion.observation.id = :observationId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
            """)
    Optional<CommunityIdentificationOpinion> findByIdAndObservationId(
            @Param("id") UUID id,
            @Param("observationId") UUID observationId
    );

    @EntityGraph(attributePaths = {"user", "observation"})
    @Query("""
            select opinion
            from CommunityIdentificationOpinion opinion
            where opinion.id = :id
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
            """)
    Optional<CommunityIdentificationOpinion> findActiveById(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"user", "observation"})
    Optional<CommunityIdentificationOpinion> findFirstByObservationIdAndUserId(
            UUID observationId,
            Integer userId
    );

    @EntityGraph(attributePaths = "user")
    @Query("""
            select opinion
            from CommunityIdentificationOpinion opinion
            where opinion.observation.id = :observationId
              and opinion.user.id = :userId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
            """)
    Optional<CommunityIdentificationOpinion> findByObservationIdAndUserId(
            @Param("observationId") UUID observationId,
            @Param("userId") Integer userId
    );

    @EntityGraph(attributePaths = "user")
    @Query("""
            select opinion
            from CommunityIdentificationOpinion opinion
            where opinion.observation.id = :observationId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
              and (
                    :hasCursor = false
                    or opinion.createdAt < :createdAt
                    or (opinion.createdAt = :createdAt and opinion.id < :opinionId)
              )
            order by opinion.createdAt desc, opinion.id desc
            """)
    List<CommunityIdentificationOpinion> findPage(
            @Param("observationId") UUID observationId,
            @Param("hasCursor") boolean hasCursor,
            @Param("createdAt") Instant createdAt,
            @Param("opinionId") UUID opinionId,
            Pageable pageable
    );

    @Query("""
            select
                opinion.taxonId as taxonId,
                max(opinion.koreanName) as koreanName,
                max(opinion.englishName) as englishName,
                max(opinion.scientificName) as scientificName,
                count(opinion) as opinionCount
            from CommunityIdentificationOpinion opinion
            where opinion.observation.id = :observationId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
            group by opinion.taxonId
            order by count(opinion) desc, max(opinion.scientificName) asc
            """)
    List<CommunityIdentificationAggregateProjection> aggregateByObservationId(
            @Param("observationId") UUID observationId
    );

    @Query("""
            select
                opinion.id as opinionId,
                observation.id as observationId,
                observation.isInvisible as observationInvisible,
                case
                    when observation.deletedAt is null then false
                    else true
                end as observationDeleted,
                case
                    when observation.deletedAt is null
                      and (
                            observation.isInvisible = false
                            or observation.user.id = :viewerUserId
                      )
                        then photo.s3ObjectKey
                    else null
                end as observationPhotoKey,
                observation.selectedKoreanName as observationKoreanName,
                observation.selectedEnglishName as observationEnglishName,
                observation.selectedScientificNameWithoutAuthor as observationScientificName,
                observer.nickname as observerNickname,
                observation.capturedAt as capturedAt,
                opinion.koreanName as opinionKoreanName,
                opinion.englishName as opinionEnglishName,
                opinion.scientificName as opinionScientificName,
                opinion.description as description,
                opinion.createdAt as createdAt,
                opinion.updatedAt as updatedAt
            from CommunityIdentificationOpinion opinion
            join opinion.observation observation
            join observation.user observer
            left join observation.photos photo on photo.imageIndex = 0
            where opinion.user.id = :userId
              and opinion.deletedAt is null
              and opinion.moderationHiddenAt is null
              and observation.moderationHiddenAt is null
              and (
                    :hasCursor = false
                    or opinion.createdAt < :createdAt
                    or (opinion.createdAt = :createdAt and opinion.id < :opinionId)
              )
            order by opinion.createdAt desc, opinion.id desc
            """)
    List<MyIdentificationOpinionProjection> findMinePage(
            @Param("userId") Integer userId,
            @Param("viewerUserId") Integer viewerUserId,
            @Param("hasCursor") boolean hasCursor,
            @Param("createdAt") Instant createdAt,
            @Param("opinionId") UUID opinionId,
            Pageable pageable
    );
}
