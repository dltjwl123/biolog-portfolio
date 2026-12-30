import { uploadPhotos } from "@/api/imageUploads";
import { apiRequest } from "./client";

import type { PlantOrgan } from "@/domain/plantOrgan";

export type { PlantOrgan } from "@/domain/plantOrgan";

const IDENTIFICATION_TIMEOUT_MS = 45_000;

export interface IdentificationPhotoRequest {
  uri: string;
  organ: PlantOrgan;
}

export interface IdentificationRequest {
  accessToken: string;
  photos: IdentificationPhotoRequest[];
  capturedAt: number;
}

export interface IdentificationCandidateImage {
  thumbnailUrl: string;
  imageUrl: string;
  author: string | null;
  license: string | null;
  citation: string | null;
}

export interface IdentificationCandidate {
  scientificName: string;
  scientificNameWithoutAuthor: string;
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  commonNames: string[];
  score: number;
  images?: IdentificationCandidateImage[];
}

export interface PredictedOrgan {
  imageIndex: number;
  organ: PlantOrgan;
  score: number;
}

export interface IdentificationResponse {
  identificationId: string;
  saveToken: string;
  bestMatch: string | null;
  bestMatchWithoutAuthor: string | null;
  bestMatchKoreanName: string | null;
  bestMatchEnglishName: string | null;
  bestMatchSpeciesName: string | null;
  candidates: IdentificationCandidate[];
  predictedOrgans: PredictedOrgan[];
  remainingRequests: number | null;
}

export async function identifyPlant(
  request: IdentificationRequest,
): Promise<IdentificationResponse> {
  const uploadSessionId: string = await uploadPhotos(request.accessToken, "IDENTIFICATION", request.photos.map((photo: IdentificationPhotoRequest): string => photo.uri));
  return apiRequest<IdentificationResponse>("/api/identifications", {
    method: "POST",
    accessToken: request.accessToken,
    json: { uploadSessionId, organs: request.photos.map((photo: IdentificationPhotoRequest): PlantOrgan => photo.organ), capturedAt: new Date(request.capturedAt).toISOString() },
    timeoutMs: IDENTIFICATION_TIMEOUT_MS,
    label: "plant-identification",
    metadata: {
      photoCount: request.photos.length,
      organs: request.photos.map((photo) => photo.organ),
    },
  });
}
