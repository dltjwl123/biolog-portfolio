import { ApiError } from "@/api/client";
import {
  NaverMapMarkerOverlay,
  NaverMapView,
  type Camera,
  type NaverMapViewRef,
  type Region,
} from "@mj-studio/react-native-naver-map";
import * as Location from "expo-location";
import { LocationAccuracy, type LocationObject } from "expo-location";
import { router, useFocusEffect, useLocalSearchParams } from "expo-router";
import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import {
  ActivityIndicator,
  Animated,
  Image,
  Platform,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  TouchableOpacity,
  View,
} from "react-native";

import {
  OBSERVATION_SEARCH_QUERY_MAX_LENGTH,
  fetchMapObservations,
  fetchObservationDetail,
  type ObservationDetailResponse,
  type ObservationMapBounds,
  type ObservationMapMarkerResponse,
  type ObservationMapMode,
  type ObservationMapPointResponse,
  type ObservationMapResponse,
} from "@/api/observations";
import {
  OPTIONAL_AUTHENTICATION_APIS,
  useApiClient,
} from "@/api/useApiClient";
import { shouldShowScientificName } from "@/domain/speciesName";
import {
  ObservationMarker,
  SELECTED_OBSERVATION_MARKER_HEIGHT,
} from "@/features/map/components/ObservationMarker";
import { useMapCardPosition } from "@/features/map/hooks/useMapCardPosition";
import { ProfileIdentity } from "@/features/profile/components/ProfileIdentity";
import { formatLocalDate } from "@/utils/dateTime";
import { firstRouteParameter } from "@/utils/routeParams";

const CLUSTER_MAX_ZOOM = 18;
const CLUSTER_ZOOM_INCREMENT = 2;
const MAP_MAX_ZOOM = 21;
const VIEWPORT_PADDING_RATIO = 0.1;
const CAMERA_IDLE_DEBOUNCE_MS = 200;
const CAMERA_ZOOM_EPSILON = 0.01;
const SEARCH_DEBOUNCE_MS = 300;
const LOCATION_TIMEOUT_MS = 10_000;
const BALLOON_WIDTH = 250;
const BALLOON_HEIGHT = 154;
const BALLOON_TAIL_HEIGHT = 10;
const BALLOON_MARKER_GAP = 2;
// 위치를 확인할 수 없을 때 표시하는 서울특별시청 중심 기본 카메라
const DEFAULT_INITIAL_CAMERA = {
  latitude: 37.5665,
  longitude: 126.978,
  zoom: 12,
};

interface ViewportState {
  region: Region;
  zoom: number;
}

interface LoadedMapRequest {
  bounds: ObservationMapBounds;
  mode: ObservationMapMode;
  zoom: number;
  query: string;
}

function getMapMode(zoom: number): ObservationMapMode {
  return zoom <= CLUSTER_MAX_ZOOM ? "clusters" : "observations";
}

function expandRegion(region: Region): ObservationMapBounds {
  const latitudePadding = region.latitudeDelta * VIEWPORT_PADDING_RATIO;
  const longitudePadding = region.longitudeDelta * VIEWPORT_PADDING_RATIO;
  return {
    south: Math.max(-85.05112878, region.latitude - latitudePadding),
    west: Math.max(-180, region.longitude - longitudePadding),
    north: Math.min(
      85.05112878,
      region.latitude + region.latitudeDelta + latitudePadding,
    ),
    east: Math.min(
      180,
      region.longitude + region.longitudeDelta + longitudePadding,
    ),
  };
}

function regionIsInsideBounds(
  region: Region,
  bounds: ObservationMapBounds,
): boolean {
  return (
    region.latitude >= bounds.south &&
    region.longitude >= bounds.west &&
    region.latitude + region.latitudeDelta <= bounds.north &&
    region.longitude + region.longitudeDelta <= bounds.east
  );
}

function clusterLabel(count: number): string {
  return count >= 1_000 ? "999+" : String(count);
}

function clusterSize(count: number): number {
  if (count >= 1_000) {
    return 38;
  }
  if (count >= 100) {
    return 34;
  }
  return 30;
}

async function getCurrentLocationWithTimeout(): Promise<LocationObject> {
  return new Promise<LocationObject>((resolve, reject) => {
    const timeout = setTimeout(() => {
      reject(new Error("현재 위치 조회 시간이 초과되었습니다."));
    }, LOCATION_TIMEOUT_MS);
    void Location.getCurrentPositionAsync({
      accuracy: LocationAccuracy.Balanced,
    }).then(
      (location) => {
        clearTimeout(timeout);
        resolve(location);
      },
      (error: unknown) => {
        clearTimeout(timeout);
        reject(error);
      },
    );
  });
}

export default function Map(): React.JSX.Element {
  const parameters = useLocalSearchParams<{ query?: string | string[] }>();
  const routeQuery = firstRouteParameter(parameters.query) ?? "";
  const search = routeQuery;
  const { requestOptionalAuth } = useApiClient();
  const mapRef = useRef<NaverMapViewRef>(null);
  const latestViewportRef = useRef<ViewportState | null>(null);
  const loadedRequestRef = useRef<LoadedMapRequest | null>(null);
  const mapRequestVersionRef = useRef<number>(0);
  const loadingMapRequestVersionRef = useRef<number>(0);
  const detailRequestVersionRef = useRef<number>(0);
  const [debouncedSearch, setDebouncedSearch] = useState<string>(routeQuery.trim());
  const [viewport, setViewport] = useState<ViewportState | null>(null);
  // iOS needs a false -> true prop change to apply the native location button setting.
  const [isShowLocationButton, setIsShowLocationButton] = useState<boolean>(
    Platform.OS !== "ios",
  );
  const [markers, setMarkers] = useState<ObservationMapMarkerResponse[]>([]);
  const [selectedObservation, setSelectedObservation] =
    useState<ObservationMapPointResponse | null>(null);
  const [observationDetail, setObservationDetail] =
    useState<ObservationDetailResponse | null>(null);
  const [isLoadingMap, setIsLoadingMap] = useState<boolean>(false);
  const [isLoadingDetail, setIsLoadingDetail] = useState<boolean>(false);
  const [mapError, setMapError] = useState<string | null>(null);
  const [detailError, setDetailError] = useState<string | null>(null);
  const [refreshVersion, setRefreshVersion] = useState<number>(0);
  const { position: cardPosition, translation: cardTranslation, updatePosition: updateCardPosition } =
    useMapCardPosition(mapRef, selectedObservation);

  const visibleMarkers = useMemo<ObservationMapMarkerResponse[]>(() => {
    if (!selectedObservation) {
      return markers;
    }
    return markers.filter(
      (marker) =>
        marker.type !== "observation" ||
        marker.observationId !== selectedObservation.observationId,
    );
  }, [markers, selectedObservation]);

  useEffect(() => {
    const timeout = setTimeout(() => {
      setDebouncedSearch(search.trim());
      if (latestViewportRef.current) {
        setViewport(latestViewportRef.current);
      }
    }, SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timeout);
  }, [search]);

  const handleCameraIdle = useCallback(
    ({ region, zoom }: Camera & { region: Region }): void => {
      updateCardPosition();
      const nextZoom = zoom ?? 15;
      const nextViewport = { region, zoom: nextZoom };
      latestViewportRef.current = nextViewport;

      const loadedRequest = loadedRequestRef.current;
      const nextMode = getMapMode(nextZoom);
      const zoomMatches =
        nextMode === "observations" ||
        (loadedRequest !== null &&
          Math.abs(loadedRequest.zoom - nextZoom) < CAMERA_ZOOM_EPSILON);
      if (
        loadedRequest &&
        loadedRequest.mode === nextMode &&
        zoomMatches &&
        regionIsInsideBounds(region, loadedRequest.bounds)
      ) {
        return;
      }
      setViewport(nextViewport);
    },
    [setViewport, updateCardPosition],
  );

  useEffect(() => {
    if (!viewport) {
      return;
    }
    const mode = getMapMode(viewport.zoom);
    const requestZoom = viewport.zoom;
    const loadedRequest = loadedRequestRef.current;
    const clusterZoomMatches =
      mode === "observations" || loadedRequest?.zoom === requestZoom;
    if (
      loadedRequest &&
      loadedRequest.mode === mode &&
      loadedRequest.query === debouncedSearch &&
      clusterZoomMatches &&
      regionIsInsideBounds(viewport.region, loadedRequest.bounds)
    ) {
      return;
    }

    const timeout = setTimeout(() => {
      const requestVersion = ++mapRequestVersionRef.current;
      loadingMapRequestVersionRef.current = requestVersion;
      const bounds = expandRegion(viewport.region);
      setIsLoadingMap(true);
      setMapError(null);
      const loadMap = async (): Promise<ObservationMapResponse> => {
        const request = {
          bounds,
          zoom: requestZoom,
          mode,
          query: debouncedSearch || undefined,
        };
        return requestOptionalAuth(
          OPTIONAL_AUTHENTICATION_APIS.mapObservations,
          (accessToken) => fetchMapObservations({ ...request, accessToken }),
        );
      };
      void loadMap()
        .then((response) => {
          if (requestVersion !== mapRequestVersionRef.current) {
            return;
          }
          setMarkers(response.markers);
          loadedRequestRef.current = {
            bounds,
            mode,
            zoom: requestZoom,
            query: debouncedSearch,
          };
          if (
            selectedObservation &&
            !response.markers.some(
              (marker) =>
                marker.type === "observation" &&
                marker.observationId === selectedObservation.observationId,
            )
          ) {
            setSelectedObservation(null);
            setObservationDetail(null);
          }
        })
        .catch((error: unknown) => {
          if (requestVersion === mapRequestVersionRef.current) {
            setMapError(
              error instanceof ApiError
                ? error.message
                : "관찰 기록을 불러오지 못했습니다.",
            );
          }
        })
        .finally(() => {
          if (requestVersion === loadingMapRequestVersionRef.current) {
            setIsLoadingMap(false);
          }
        });
    }, CAMERA_IDLE_DEBOUNCE_MS);

    return (): void => {
      clearTimeout(timeout);
      mapRequestVersionRef.current += 1;
    };
  }, [
    debouncedSearch,
    requestOptionalAuth,
    refreshVersion,
    selectedObservation,
    viewport,
  ]);

  useFocusEffect(
    useCallback(() => {
      loadedRequestRef.current = null;
      if (latestViewportRef.current) {
        setViewport(latestViewportRef.current);
      }
      setRefreshVersion((current) => current + 1);
    }, [setRefreshVersion, setViewport]),
  );

  useFocusEffect(
    useCallback(() => {
      let isActive = true;

      async function prepareLocation(): Promise<void> {
        try {
          const { status } = await Location.requestForegroundPermissionsAsync();
          if (status !== "granted") {
            return;
          }
          const currentLocation = await getCurrentLocationWithTimeout();
          if (!isActive) {
            return;
          }
          mapRef.current?.animateCameraTo({
            latitude: currentLocation.coords.latitude,
            longitude: currentLocation.coords.longitude,
            zoom: 15,
            duration: 300,
            easing: "EaseOut",
          });
          mapRef.current?.setLocationTrackingMode("Follow");
        } catch {
          // 위치 조회 실패 시 서울 중심 기본 지도를 유지합니다.
        }
      }

      void prepareLocation();
      return () => {
        isActive = false;
      };
    }, []),
  );

  const closeDetail = (): void => {
    detailRequestVersionRef.current += 1;
    setSelectedObservation(null);
    setObservationDetail(null);
    setDetailError(null);
    setIsLoadingDetail(false);
  };

  const loadDetail = useCallback(
    async (observation: ObservationMapPointResponse): Promise<void> => {
      const requestVersion = ++detailRequestVersionRef.current;
      setIsLoadingDetail(true);
      setDetailError(null);
      try {
        const detail = await requestOptionalAuth(
          OPTIONAL_AUTHENTICATION_APIS.observationDetail,
          (accessToken) =>
            fetchObservationDetail(accessToken, observation.observationId),
        );
        if (requestVersion === detailRequestVersionRef.current) {
          setObservationDetail(detail);
        }
      } catch (error: unknown) {
        if (requestVersion === detailRequestVersionRef.current) {
          setDetailError(
            error instanceof ApiError
              ? error.message
              : "상세 정보를 불러오지 못했습니다.",
          );
        }
      } finally {
        if (requestVersion === detailRequestVersionRef.current) {
          setIsLoadingDetail(false);
        }
      }
    },
    [requestOptionalAuth],
  );

  const selectObservation = (observation: ObservationMapPointResponse): void => {
    if (selectedObservation?.observationId === observation.observationId) {
      closeDetail();
      return;
    }
    setSelectedObservation({ ...observation });
    setObservationDetail(null);
    void loadDetail(observation);
  };

  const moveToCluster = (latitude: number, longitude: number): void => {
    const currentZoom = viewport?.zoom ?? CLUSTER_MAX_ZOOM;
    mapRef.current?.animateCameraTo({
      latitude,
      longitude,
      zoom: Math.min(MAP_MAX_ZOOM, currentZoom + CLUSTER_ZOOM_INCREMENT),
      duration: 300,
      easing: "EaseOut",
    });
  };

  const openObservationDetail = (observationId: string): void => {
    router.push({
      pathname: "/observations/[observationId]",
      params: { observationId },
    });
  };

  const selectedBalloonHeight: number = BALLOON_HEIGHT;
  const selectedOverlayHeight: number = selectedBalloonHeight
    + BALLOON_TAIL_HEIGHT
    + BALLOON_MARKER_GAP
    + SELECTED_OBSERVATION_MARKER_HEIGHT;

  return (
    <View style={styles.container}>
      <View style={styles.searchbar}>
        <TextInput
          maxLength={OBSERVATION_SEARCH_QUERY_MAX_LENGTH}
          onChangeText={(query: string): void => router.setParams({ query })}
          placeholder="식물 이름을 검색하세요"
          placeholderTextColor="#92A092"
          style={styles.input}
          value={search}
        />
      </View>

      <View style={styles.mapBox}>
        <NaverMapView
          initialCamera={DEFAULT_INITIAL_CAMERA}
          isShowLocationButton={isShowLocationButton}
          onCameraChanged={updateCardPosition}
          onCameraIdle={handleCameraIdle}
          onInitialized={(): void => {
            setIsShowLocationButton(true);
            updateCardPosition();
          }}
          onLayout={updateCardPosition}
          onTapMap={closeDetail}
          ref={mapRef}
          style={styles.map}
        >
            {visibleMarkers.map((marker, index) => {
              if (marker.type === "cluster") {
                const size: number = clusterSize(marker.count);
                return (
                  <NaverMapMarkerOverlay
                    anchor={{ x: 0.5, y: 0.5 }}
                    // iOS captures custom children before Text may be drawn.
                    // Render the count through the map SDK instead of the snapshot.
                    caption={{
                      text: clusterLabel(marker.count),
                      align: "Center",
                      color: "#FFFFFF",
                      haloColor: "transparent",
                      textSize: 11,
                    }}
                    height={size}
                    key={`cluster-${marker.latitude}-${marker.longitude}-${index}`}
                    latitude={marker.latitude}
                    longitude={marker.longitude}
                    onTap={() => moveToCluster(marker.latitude, marker.longitude)}
                    width={size}
                  >
                    <View
                      collapsable={false}
                      key={size}
                      style={[
                        styles.clusterMarker,
                        { width: size, height: size, borderRadius: size / 2 },
                      ]}
                    />
                  </NaverMapMarkerOverlay>
                );
              }
              return (
                <ObservationMarker
                  key={marker.observationId}
                  observation={marker}
                  onTap={() => selectObservation(marker)}
                />
              );
            })}

            {selectedObservation ? (
              <ObservationMarker
                observation={selectedObservation}
                onTap={closeDetail}
                selected
              />
            ) : null}
        </NaverMapView>

        {selectedObservation && cardPosition ? (
          <Animated.View
            pointerEvents="box-none"
            style={[styles.selectedOverlay, {
              left: -BALLOON_WIDTH / 2,
              top: -selectedOverlayHeight,
              transform: cardTranslation.getTranslateTransform(),
            }]}
          >
            <Pressable
              accessibilityLabel={`${selectedObservation.speciesName} 관찰 보기`}
              accessibilityRole="button"
              hitSlop={0}
              onPress={() => openObservationDetail(selectedObservation.observationId)}
              pressRetentionOffset={0}
              style={[styles.markerBalloon, { height: selectedBalloonHeight }]}
            >
              {observationDetail?.imageUrl ? (
                <Image
                  source={{ uri: observationDetail.imageUrl }}
                  style={styles.balloonImage}
                />
              ) : (
                <View style={styles.balloonImageFallback}>
                  {isLoadingDetail ? (
                    <ActivityIndicator color="#3C9A5F" />
                  ) : (
                    <Text style={styles.fallbackText}>사진 없음</Text>
                  )}
                </View>
              )}
              <View style={styles.balloonContent}>
                <Text numberOfLines={1} style={styles.balloonTitle}>
                  {selectedObservation.speciesName}
                </Text>
                {shouldShowScientificName(selectedObservation) ? (
                  <Text numberOfLines={2} style={styles.balloonScientificName}>
                    {selectedObservation.scientificName}
                  </Text>
                ) : null}
                <Text style={styles.balloonMeta}>
                  {formatLocalDate(selectedObservation.capturedAt, "numeric")}
                </Text>
                {selectedObservation.isObscured
                  && !selectedObservation.isMine ? (
                  <View style={styles.obscuredLocationBadge}>
                    <Text style={styles.obscuredLocationBadgeText}>위치 흐림</Text>
                  </View>
                ) : null}
                {observationDetail ? (
                  <View pointerEvents="none">
                    <ProfileIdentity
                      label="관찰자"
                      nickname={observationDetail.observerNickname}
                      thumbnailUrl={observationDetail.observerThumbnailUrl}
                      userId={observationDetail.observerId}
                    />
                  </View>
                ) : null}
                {detailError ? (
                  <TouchableOpacity
                    onPress={(event): void => {
                      event.stopPropagation();
                      void loadDetail(selectedObservation);
                    }}
                  >
                    <Text style={styles.retryText}>다시 시도</Text>
                  </TouchableOpacity>
                ) : null}
              </View>
            </Pressable>
            <View pointerEvents="none" style={styles.balloonTail} />
          </Animated.View>
        ) : null}

        {isLoadingMap ? (
          <View style={styles.syncBadge}>
            <ActivityIndicator color="#3C9A5F" size="small" />
            <Text style={styles.syncText}>관찰 기록 불러오는 중</Text>
          </View>
        ) : null}

        {mapError ? (
          <TouchableOpacity
            onPress={() => {
              loadedRequestRef.current = null;
              setRefreshVersion((current) => current + 1);
            }}
            style={styles.errorBadge}
          >
            <Text numberOfLines={2} style={styles.errorText}>
              {mapError} · 눌러서 다시 시도
            </Text>
          </TouchableOpacity>
        ) : null}

      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
    backgroundColor: "#F6F8F5",
    gap: 12,
    paddingHorizontal: 20,
    paddingTop: 16,
    paddingBottom: 12,
  },
  searchbar: {
    height: 48,
    borderWidth: 1,
    borderColor: "#DFE8DF",
    borderRadius: 14,
    paddingHorizontal: 16,
    backgroundColor: "#fff",
    shadowColor: "#1D2B1D",
    shadowOffset: { width: 0, height: 2 },
    shadowOpacity: 0.05,
    shadowRadius: 6,
    elevation: 2,
  },
  input: { flex: 1, fontSize: 16, color: "#333" },
  mapBox: {
    flex: 1,
    borderRadius: 20,
    overflow: "hidden",
    position: "relative",
    backgroundColor: "#EAF0E8",
    borderWidth: 1,
    borderColor: "#DFE8DF",
  },
  map: { flex: 1 },
  syncBadge: {
    position: "absolute",
    alignSelf: "center",
    top: 12,
    flexDirection: "row",
    alignItems: "center",
    gap: 8,
    borderRadius: 18,
    paddingHorizontal: 14,
    paddingVertical: 9,
    backgroundColor: "#fff",
    elevation: 4,
  },
  syncText: { color: "#36543B", fontSize: 13 },
  errorBadge: {
    position: "absolute",
    left: 12,
    right: 12,
    top: 12,
    borderRadius: 12,
    paddingHorizontal: 14,
    paddingVertical: 10,
    backgroundColor: "#FFF4F2",
    elevation: 4,
  },
  errorText: { color: "#A43D32", textAlign: "center", fontSize: 13 },
  clusterMarker: {
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 2,
    borderColor: "#FFFFFF",
    backgroundColor: "#3C9A5F",
    shadowColor: "#152015",
    shadowOpacity: 0.2,
    shadowRadius: 4,
    elevation: 5,
  },
  selectedOverlay: {
    position: "absolute",
    width: BALLOON_WIDTH,
    alignItems: "center",
  },
  markerBalloon: {
    width: BALLOON_WIDTH,
    height: BALLOON_HEIGHT,
    flexDirection: "row",
    gap: 10,
    padding: 10,
    borderWidth: 1,
    borderColor: "#D7E2D7",
    borderRadius: 16,
    backgroundColor: "#fff",
    shadowColor: "#152015",
    shadowOffset: { width: 0, height: 5 },
    shadowOpacity: 0.18,
    shadowRadius: 10,
    elevation: 8,
  },
  balloonImage: { width: 92, height: 134, borderRadius: 10 },
  balloonImageFallback: {
    width: 92,
    height: 134,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 10,
    backgroundColor: "#EAF0E8",
  },
  fallbackText: { color: "#718075", fontSize: 12 },
  balloonContent: { flex: 1, justifyContent: "center" },
  balloonTitle: { color: "#1E2D21", fontSize: 17, fontWeight: "700" },
  balloonScientificName: {
    marginTop: 4,
    color: "#3C9A5F",
    fontSize: 12,
    fontStyle: "italic",
  },
  balloonMeta: { marginTop: 7, color: "#667368", fontSize: 12 },
  obscuredLocationBadge: {
    alignSelf: "flex-start",
    marginTop: 6,
    borderRadius: 10,
    paddingHorizontal: 7,
    paddingVertical: 3,
    backgroundColor: "#EAF5EC",
  },
  obscuredLocationBadgeText: {
    color: "#287A3F",
    fontSize: 10,
    fontWeight: "800",
  },
  retryText: { marginTop: 6, color: "#A43D32", fontSize: 12, fontWeight: "700" },
  balloonTail: {
    width: 0,
    height: 0,
    borderLeftWidth: 10,
    borderRightWidth: 10,
    borderTopWidth: BALLOON_TAIL_HEIGHT,
    borderLeftColor: "transparent",
    borderRightColor: "transparent",
    borderTopColor: "#fff",
  },
});
