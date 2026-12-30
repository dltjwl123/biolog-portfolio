package com.biolog.biologserver.observation.domain;

import com.biolog.biologserver.identification.domain.PlantOrgan;
import com.biolog.biologserver.identification.dto.PendingIdentification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "observation_photos")
public class ObservationPhoto {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "observation_id", nullable = false)
    private Observation observation;
    @Column(name = "image_index", nullable = false) private int imageIndex;
    @Column(name = "s3_object_key", nullable = false, length = 512) private String s3ObjectKey;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private PlantOrgan organ;
    @Column(nullable = false) private int width;
    @Column(nullable = false) private int height;
    @Column(name = "original_size", nullable = false) private long originalSize;
    @Column(name = "optimized_size", nullable = false) private long optimizedSize;
    @Column(name = "content_type", nullable = false, length = 32) private String contentType;

    protected ObservationPhoto() {
    }

    static ObservationPhoto create(Observation observation, PendingIdentification.Photo photo, String key) {
        ObservationPhoto entity = new ObservationPhoto();
        entity.observation = observation;
        entity.imageIndex = photo.imageIndex();
        entity.s3ObjectKey = key;
        entity.organ = photo.organ();
        entity.width = photo.width();
        entity.height = photo.height();
        entity.originalSize = photo.originalSize();
        entity.optimizedSize = photo.optimizedSize();
        entity.contentType = "image/jpeg";
        return entity;
    }

    public String getS3ObjectKey() {
        return s3ObjectKey;
    }

    public int getImageIndex() {
        return imageIndex;
    }

    public PlantOrgan getOrgan() {
        return organ;
    }
}
