package com.biolog.biologserver.observation.domain;

import com.biolog.biologserver.identification.dto.IdentificationResponse;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "observation_candidates")
public class ObservationCandidate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "observation_id", nullable = false)
    private Observation observation;
    @Column(name = "candidate_index", nullable = false) private int candidateIndex;
    @Column(name = "scientific_name", nullable = false, length = 255) private String scientificName;
    @Column(name = "scientific_name_without_author", nullable = false, length = 255)
    private String scientificNameWithoutAuthor;
    @Column(name = "korean_name", length = 255) private String koreanName;
    @Column(name = "english_name", length = 255) private String englishName;
    @Column(nullable = false) private double score;

    @ElementCollection
    @CollectionTable(name = "observation_candidate_common_names", joinColumns = @JoinColumn(name = "candidate_id"))
    @OrderColumn(name = "name_index")
    @Column(name = "common_name", nullable = false, length = 255)
    private List<String> commonNames = new ArrayList<>();

    protected ObservationCandidate() {
    }

    static ObservationCandidate create(
            Observation observation,
            int index,
            IdentificationResponse.Candidate candidate
    ) {
        ObservationCandidate entity = new ObservationCandidate();
        entity.observation = observation;
        entity.candidateIndex = index;
        entity.scientificName = candidate.scientificName();
        entity.scientificNameWithoutAuthor = candidate.scientificNameWithoutAuthor();
        entity.koreanName = candidate.koreanName();
        entity.englishName = candidate.englishName();
        entity.score = candidate.score();
        entity.commonNames.addAll(candidate.commonNames());
        return entity;
    }

    public int getCandidateIndex() { return candidateIndex; }
    public String getScientificNameWithoutAuthor() { return scientificNameWithoutAuthor; }
    public String getKoreanName() { return koreanName; }
    public String getEnglishName() { return englishName; }
    public double getScore() { return score; }
}
