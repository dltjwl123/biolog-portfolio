import { apiRequest } from "./client";

import type { ChallengeAwareResponse } from "@/api/challenges";
import type { PlantOrgan } from "@/domain/plantOrgan";

export const OBSERVATION_SEARCH_QUERY_MAX_LENGTH = 50;
export type ObservationVisibility = "public" | "obscured" | "private";

export interface SaveObservationRequest {
  accessToken: string;
  identificationId: string;
  saveToken: string;
  selectedCandidateIndex: number;
  visibility: ObservationVisibility;
  location?: {
    latitude: number;
    longitude: number;
  };
}

export interface SaveObservationResponse {
  observationId: string;
  photoCount: number;
  createdAt: string;
  isInvisible: boolean;
  visibility: ObservationVisibility;
}

export type ObservationMapMode = "clusters" | "observations";

export interface ObservationMapBounds {
  south: number;
  west: number;
  north: number;
  east: number;
}

export interface ObservationMapPointResponse {
  type: "observation";
  observationId: string;
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  latitude: number;
  longitude: number;
  capturedAt: string;
  isMine: boolean;
  isUserSelectedLocation: boolean;
  isObscured: boolean;
  count: null;
}

export interface ObservationMapClusterResponse {
  type: "cluster";
  observationId: null;
  koreanName: null;
  englishName: null;
  speciesName: null;
  scientificName: null;
  latitude: number;
  longitude: number;
  capturedAt: null;
  isMine: null;
  isUserSelectedLocation: null;
  isObscured: null;
  count: number;
}

export type ObservationMapMarkerResponse =
  | ObservationMapPointResponse
  | ObservationMapClusterResponse;

export interface ObservationMapResponse {
  markers: ObservationMapMarkerResponse[];
}

export interface ObservationDetailResponse {
  observationId: string;
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  latitude: number;
  longitude: number;
  isUserSelectedLocation: boolean;
  capturedAt: string;
  isMine: boolean;
  isInvisible: boolean;
  visibility: ObservationVisibility;
  observerId: number;
  observerNickname: string;
  observerThumbnailUrl: string | null;
  imageUrl: string | null;
  photos: ObservationDetailPhotoResponse[];
  aiIdentification: ObservationAiIdentification | null;
}

export interface RecentObservationResponse {
  observationId: string;
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  capturedAt: string;
  observerId: number;
  observerNickname: string;
  representativeImageUrl: string | null;
}

export interface RecentObservationsResponse {
  observations: RecentObservationResponse[];
}

export interface ObservationAiCandidate {
  candidateIndex: number;
  speciesName: string;
  koreanName: string | null;
  englishName: string | null;
  scientificName: string;
  confidence: number;
}

export interface ObservationAiIdentification {
  provider: "plantnet";
  modelVersion: string | null;
  selectedCandidateIndex: number;
  candidates: ObservationAiCandidate[];
}


export interface ObservationDetailPhotoResponse {
  imageIndex: number;
  imageUrl: string;
  organ: PlantOrgan;
}

export interface ObservationCollectionEntryResponse {
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  observationCount: number;
  invisibleObservationCount: number;
  firstObservedAt: string;
  lastObservedAt: string;
  representativeImageUrl: string | null;
}

export interface ObservationCollectionResponse {
  speciesCount: number;
  observationCount: number;
  entries: ObservationCollectionEntryResponse[];
  nextCursor: string | null;
}

export interface ObservationCollectionSpeciesObservationResponse {
  observationId: string;
  capturedAt: string;
  imageUrl: string | null;
  isInvisible: boolean;
}

export interface ObservationCollectionSpeciesResponse {
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  observationCount: number;
  firstObservedAt: string;
  lastObservedAt: string;
  representativeImageUrl: string | null;
  observations: ObservationCollectionSpeciesObservationResponse[];
  nextCursor: string | null;
}

export interface PublicCatalogEntry {
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  observationCount: number;
  representativeImageUrl: string | null;
  representativeObservationId: string;
}

export interface PublicCatalogResponse {
  entries: PublicCatalogEntry[];
  nextCursor: string | null;
}

export interface PublicCatalogObservation {
  observationId: string;
  capturedAt: string;
  imageUrl: string | null;
}

export interface PublicCatalogSpeciesResponse {
  koreanName: string | null;
  englishName: string | null;
  speciesName: string;
  scientificName: string;
  observationCount: number;
  firstObservedAt: string;
  lastObservedAt: string;
  representativeImageUrl: string | null;
  representativeObservationId: string;
  observations: PublicCatalogObservation[];
  nextCursor: string | null;
}

export interface CommunityIdentificationOpinionResponse {
  opinionId: string;
  taxonId: number;
  koreanName: string | null;
  englishName: string | null;
  scientificName: string;
  speciesName: string;
  description: string | null;
  identifierId: number;
  identifierNickname: string;
  identifierThumbnailUrl: string | null;
  mine: boolean;
  createdAt: string;
  updatedAt: string;
  edited: boolean;
}

export interface CommunityIdentificationAggregateResponse {
  taxonId: number;
  koreanName: string | null;
  englishName: string | null;
  scientificName: string;
  speciesName: string;
  opinionCount: number;
  percentage: number;
  top: boolean;
}

export interface CommunityIdentificationOpinionsResponse {
  totalOpinionCount: number;
  speciesCount: number;
  aggregates: CommunityIdentificationAggregateResponse[];
  opinions: CommunityIdentificationOpinionResponse[];
  nextCursor: string | null;
  myOpinion: CommunityIdentificationOpinionResponse | null;
}

export interface MyIdentificationOpinionResponse {
  opinionId: string;
  observationId: string;
  observationInvisible: boolean;
  observationDeleted: boolean;
  observationImageUrl: string | null;
  observationSpeciesName: string;
  observationScientificName: string;
  observerNickname: string;
  capturedAt: string;
  opinionSpeciesName: string;
  opinionScientificName: string;
  description: string | null;
  createdAt: string;
  updatedAt: string;
  edited: boolean;
}

export interface MyIdentificationOpinionsResponse {
  entries: MyIdentificationOpinionResponse[];
  nextCursor: string | null;
}

export interface UserActivityPreviewResponse {
  speciesCount: number;
  observationCount: number;
  invisibleObservationCount: number;
  collectionEntries: ObservationCollectionEntryResponse[];
  identificationOpinionCount: number;
  identificationOpinions: MyIdentificationOpinionResponse[];
}

export interface SaveCommunityIdentificationOpinionRequest {
  accessToken: string;
  observationId: string;
  taxonId: number;
  description: string;
}

export async function saveObservation(
  request: SaveObservationRequest,
): Promise<ChallengeAwareResponse<SaveObservationResponse>> {
  return apiRequest<ChallengeAwareResponse<SaveObservationResponse>>(
    "/api/observations",
    {
      method: "POST",
      accessToken: request.accessToken,
      headers: {
        "Idempotency-Key": request.identificationId,
      },
      json: {
        saveToken: request.saveToken,
        selectedCandidateIndex: request.selectedCandidateIndex,
        visibility: request.visibility,
        latitude: request.location?.latitude,
        longitude: request.location?.longitude,
      },
      label: "save-observation",
      metadata: {
        identificationId: request.identificationId,
        selectedCandidateIndex: request.selectedCandidateIndex,
      },
    },
  );
}

export async function updateObservation(
  accessToken: string,
  observationId: string,
  visibility: ObservationVisibility,
): Promise<void> {
  return apiRequest<void>(
    `/api/observations/${encodeURIComponent(observationId)}`,
    {
      method: "PATCH",
      accessToken,
      json: { visibility },
      label: "update-observation",
    },
  );
}

export async function deleteObservation(
  accessToken: string,
  observationId: string,
): Promise<void> {
  return apiRequest<void>(
    `/api/observations/${encodeURIComponent(observationId)}`,
    {
      method: "DELETE",
      accessToken,
      label: "delete-observation",
    },
  );
}

export interface FetchMapObservationsRequest {
  accessToken?: string;
  bounds: ObservationMapBounds;
  zoom: number;
  mode: ObservationMapMode;
  query?: string;
}

export async function fetchMapObservations(
  request: FetchMapObservationsRequest,
): Promise<ObservationMapResponse> {
  const parameters = new URLSearchParams({
    south: String(request.bounds.south),
    west: String(request.bounds.west),
    north: String(request.bounds.north),
    east: String(request.bounds.east),
    zoom: String(request.zoom),
    mode: request.mode,
  });
  if (request.query) {
    parameters.set("query", request.query);
  }
  return apiRequest<ObservationMapResponse>(
    `/api/observations/map?${parameters.toString()}`,
    {
      accessToken: request.accessToken,
      label: "fetch-map-observations",
      logResponseBody: false,
    },
  );
}

export async function fetchObservationDetail(
  accessToken: string | undefined,
  observationId: string,
): Promise<ObservationDetailResponse> {
  return apiRequest<ObservationDetailResponse>(
    `/api/observations/${encodeURIComponent(observationId)}`,
    {
      accessToken,
      label: "fetch-observation-detail",
      logResponseBody: false,
    },
  );
}

export async function fetchRecentObservations(
  limit: number = 20,
): Promise<RecentObservationsResponse> {
  const parameters = new URLSearchParams({ limit: String(limit) });
  return apiRequest<RecentObservationsResponse>(
    `/api/observations/recent?${parameters.toString()}`,
    {
      label: "fetch-recent-observations",
      logResponseBody: false,
    },
  );
}

export async function fetchObservationCollection(
  accessToken: string | undefined,
  userId: number,
  cursor?: string,
): Promise<ObservationCollectionResponse> {
  const parameters = new URLSearchParams();
  if (cursor) {
    parameters.set("cursor", cursor);
  }
  const query: string = parameters.size > 0 ? `?${parameters.toString()}` : "";
  return apiRequest<ObservationCollectionResponse>(
    `/api/users/${encodeURIComponent(String(userId))}/collection${query}`,
    {
      accessToken,
      label: "fetch-observation-collection",
      logResponseBody: false,
    },
  );
}

export async function fetchUserActivityPreview(
  accessToken: string | undefined,
  userId: number,
): Promise<UserActivityPreviewResponse> {
  return apiRequest<UserActivityPreviewResponse>(
    `/api/users/${encodeURIComponent(String(userId))}/activity-preview`,
    {
      accessToken,
      label: "fetch-user-activity-preview",
      logResponseBody: false,
    },
  );
}

export async function fetchObservationCollectionSpecies(
  accessToken: string | undefined,
  userId: number,
  scientificName: string,
  cursor?: string,
): Promise<ObservationCollectionSpeciesResponse> {
  const parameters = new URLSearchParams({ scientificName });
  if (cursor) {
    parameters.set("cursor", cursor);
  }
  return apiRequest<ObservationCollectionSpeciesResponse>(
    `/api/users/${encodeURIComponent(String(userId))}/collection/species?${parameters.toString()}`,
    {
      accessToken,
      label: "fetch-observation-collection-species",
      logResponseBody: false,
    },
  );
}

export async function fetchPublicCatalog(
  limit: number = 20,
  cursor?: string,
  searchName: string = "",
): Promise<PublicCatalogResponse> {
  const parameters = new URLSearchParams({
    limit: String(limit),
    searchName,
  });
  if (cursor) {
    parameters.set("cursor", cursor);
  }
  return apiRequest<PublicCatalogResponse>(
    `/api/catalog?${parameters.toString()}`,
    {
      label: "fetch-public-catalog",
      logResponseBody: false,
    },
  );
}

export async function fetchPublicCatalogSpecies(
  scientificName: string,
  cursor?: string,
): Promise<PublicCatalogSpeciesResponse> {
  const parameters = new URLSearchParams({ scientificName });
  if (cursor) {
    parameters.set("cursor", cursor);
  }
  return apiRequest<PublicCatalogSpeciesResponse>(
    `/api/catalog/species?${parameters.toString()}`,
    {
      label: "fetch-public-catalog-species",
      logResponseBody: false,
    },
  );
}

export async function fetchCommunityIdentificationOpinions(
  accessToken: string | undefined,
  observationId: string,
  cursor?: string,
): Promise<CommunityIdentificationOpinionsResponse> {
  const parameters = new URLSearchParams();
  if (cursor) {
    parameters.set("cursor", cursor);
  }
  const query = parameters.size > 0 ? `?${parameters.toString()}` : "";
  return apiRequest<CommunityIdentificationOpinionsResponse>(
    `/api/observations/${encodeURIComponent(observationId)}/identification-opinions${query}`,
    {
      accessToken,
      label: "fetch-community-identification-opinions",
      logResponseBody: false,
    },
  );
}

export async function fetchIdentificationOpinions(
  accessToken: string | undefined,
  userId: number,
  cursor?: string,
): Promise<MyIdentificationOpinionsResponse> {
  const parameters = new URLSearchParams();
  if (cursor) {
    parameters.set("cursor", cursor);
  }
  const query = parameters.size > 0 ? `?${parameters.toString()}` : "";
  return apiRequest<MyIdentificationOpinionsResponse>(
    `/api/users/${encodeURIComponent(String(userId))}/identification-opinions${query}`,
    {
      accessToken,
      label: "fetch-identification-opinions",
      logResponseBody: false,
    },
  );
}

export async function createCommunityIdentificationOpinion(
  request: SaveCommunityIdentificationOpinionRequest,
): Promise<ChallengeAwareResponse<CommunityIdentificationOpinionResponse>> {
  return apiRequest<
    ChallengeAwareResponse<CommunityIdentificationOpinionResponse>
  >(
    `/api/observations/${encodeURIComponent(request.observationId)}/identification-opinions`,
    {
      method: "POST",
      accessToken: request.accessToken,
      json: {
        taxonId: request.taxonId,
        description: request.description,
      },
      label: "post-community-identification-opinion",
    },
  );
}

export async function updateCommunityIdentificationOpinion(
  request: SaveCommunityIdentificationOpinionRequest & { opinionId: string },
): Promise<CommunityIdentificationOpinionResponse> {
  return saveCommunityIdentificationOpinion("PUT", request, request.opinionId);
}

async function saveCommunityIdentificationOpinion(
  method: "PUT",
  request: SaveCommunityIdentificationOpinionRequest,
  opinionId?: string,
): Promise<CommunityIdentificationOpinionResponse> {
  const suffix = opinionId ? `/${encodeURIComponent(opinionId)}` : "";
  return apiRequest<CommunityIdentificationOpinionResponse>(
    `/api/observations/${encodeURIComponent(request.observationId)}/identification-opinions${suffix}`,
    {
      method,
      accessToken: request.accessToken,
      json: {
        taxonId: request.taxonId,
        description: request.description,
      },
      label: `${method.toLowerCase()}-community-identification-opinion`,
    },
  );
}

export async function deleteCommunityIdentificationOpinion(
  accessToken: string,
  observationId: string,
  opinionId: string,
): Promise<void> {
  return apiRequest<void>(
    `/api/observations/${encodeURIComponent(observationId)}/identification-opinions/${encodeURIComponent(opinionId)}`,
    {
      method: "DELETE",
      accessToken,
      label: "delete-community-identification-opinion",
    },
  );
}
