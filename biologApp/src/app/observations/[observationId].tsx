import {
  NaverMapMarkerOverlay,
  NaverMapView,
  type Camera,
} from "@mj-studio/react-native-naver-map";
import {
  router,
  useFocusEffect,
  useLocalSearchParams,
} from "expo-router";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  FlatList,
  Image,
  type LayoutChangeEvent,
  type NativeScrollEvent,
  type NativeSyntheticEvent,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import { ApiError } from "@/api/client";
import {
  deleteObservation,
  fetchObservationDetail,
  type ObservationAiCandidate,
  type ObservationAiIdentification,
  type ObservationDetailPhotoResponse,
  type ObservationDetailResponse,
  type ObservationVisibility,
  updateObservation,
} from "@/api/observations";
import {
  OPTIONAL_AUTHENTICATION_APIS,
  useApiClient,
} from "@/api/useApiClient";
import { getPlantOrganLabel } from "@/domain/plantOrgan";
import { shouldShowScientificName } from "@/domain/speciesName";
import { CommunityIdentificationSection } from "@/features/community-identification/CommunityIdentificationSection";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { openLogin } from "@/features/auth/navigation";
import { ReportDialog } from "@/features/moderation/ReportDialog";
import { ProfileIdentity } from "@/features/profile/components/ProfileIdentity";
import { ObservationVisibilitySelector } from "@/features/observation/components/ObservationVisibilitySelector";
import { formatLocalDateTime } from "@/utils/dateTime";
import { firstRouteParameter } from "@/utils/routeParams";

const DETAIL_MAP_ZOOM = 16;
const MAP_HEIGHT = 220;
const LOCATION_MARKER_WIDTH = 32;
const LOCATION_MARKER_HEIGHT = 40;
const OBSCURED_MARKER_IMAGE = require("../../../assets/images/map/observation-obscured.png");

function formatConfidence(confidence: number): string {
  return `${(confidence * 100).toFixed(1)}%`;
}

function getObservationAccessMessage(error: ApiError): string | null {
  if (error.status === 403) {
    return "비공개 전환된 관찰내역입니다.";
  }
  if (error.status === 410) {
    return "삭제된 관찰내역입니다.";
  }
  return null;
}

interface AiIdentificationSectionProps {
  identification: ObservationAiIdentification;
}

function AiIdentificationSection({
  identification,
}: AiIdentificationSectionProps): React.JSX.Element | null {
  const [isExpanded, setIsExpanded] = useState<boolean>(false);
  const selectedCandidate =
    identification.candidates.find(
      (candidate: ObservationAiCandidate): boolean =>
        candidate.candidateIndex === identification.selectedCandidateIndex,
    ) ?? null;

  if (selectedCandidate === null) {
    return null;
  }

  return (
    <View style={styles.aiSection}>
      <Text style={styles.sectionTitle}>AI가 찾은 식물</Text>
      <View style={styles.aiCard}>
        <View style={styles.aiSummaryHeader}>
          <View style={styles.aiSummaryNames}>
            <Text style={styles.aiSpeciesName}>{selectedCandidate.speciesName}</Text>
            {shouldShowScientificName(selectedCandidate) ? (
              <Text style={styles.aiScientificName}>
                {selectedCandidate.scientificName}
              </Text>
            ) : null}
          </View>
          <Text style={styles.confidenceText}>
            {formatConfidence(selectedCandidate.confidence)}
          </Text>
        </View>
        <View style={styles.badgeRow}>
          <View style={styles.selectedBadge}>
            <Text style={styles.selectedBadgeText}>관찰자 선택</Text>
          </View>
          {selectedCandidate.candidateIndex === 0 ? (
            <View style={styles.rankBadge}>
              <Text style={styles.rankBadgeText}>AI 1순위</Text>
            </View>
          ) : null}
        </View>

        <Pressable
          accessibilityRole="button"
          accessibilityState={{ expanded: isExpanded }}
          onPress={() => setIsExpanded((current: boolean): boolean => !current)}
          style={({ pressed }) => [
            styles.expandButton,
            pressed ? styles.pressed : null,
          ]}
        >
          <Text style={styles.expandButtonText}>
            {isExpanded ? "AI 후보 접기" : `AI 후보 ${identification.candidates.length}개 보기`}
          </Text>
          <Text style={styles.expandButtonIcon}>{isExpanded ? "⌃" : "⌄"}</Text>
        </Pressable>

        {isExpanded ? (
          <View style={styles.candidateList}>
            {identification.candidates.map(
              (candidate: ObservationAiCandidate, index: number) => (
                <View key={candidate.candidateIndex}>
                  {index > 0 ? <View style={styles.candidateDivider} /> : null}
                  <View style={styles.candidateRow}>
                    <Text style={styles.candidateRank}>
                      {candidate.candidateIndex + 1}
                    </Text>
                    <View style={styles.candidateNames}>
                      <Text style={styles.candidateSpeciesName}>
                        {candidate.speciesName}
                      </Text>
                      {shouldShowScientificName(candidate) ? (
                        <Text style={styles.candidateScientificName}>
                          {candidate.scientificName}
                        </Text>
                      ) : null}
                      <View style={styles.badgeRow}>
                        {candidate.candidateIndex === 0 ? (
                          <View style={styles.rankBadge}>
                            <Text style={styles.rankBadgeText}>AI 1순위</Text>
                          </View>
                        ) : null}
                        {candidate.candidateIndex ===
                        identification.selectedCandidateIndex ? (
                          <View style={styles.selectedBadge}>
                            <Text style={styles.selectedBadgeText}>관찰자 선택</Text>
                          </View>
                        ) : null}
                      </View>
                    </View>
                    <Text style={styles.candidateConfidence}>
                      {formatConfidence(candidate.confidence)}
                    </Text>
                  </View>
                </View>
              ),
            )}
          </View>
        ) : null}

        <View style={styles.aiInfoBox}>
          <Text style={styles.aiDisclaimer}>
            AI 추천 점수는 촬영 당시 참고 점수이며 실제 정답 확률이나 커뮤니티
            합의를 의미하지 않습니다. 후보 점수의 합계는 100%가 아닐 수
            있습니다.
          </Text>
        </View>
      </View>
    </View>
  );
}

interface PhotoCarouselProps {
  photos: ObservationDetailPhotoResponse[];
}

function PhotoCarousel({ photos }: PhotoCarouselProps): React.JSX.Element {
  const { width } = useWindowDimensions();
  const insets = useSafeAreaInsets();
  const [selectedIndex, setSelectedIndex] = useState<number>(0);
  const carouselWidth = Math.max(1, width - insets.left - insets.right);
  const carouselHeight = Math.min(440, Math.max(300, carouselWidth * 0.9));
  const selectedPhoto = photos[selectedIndex] ?? null;

  const handleScrollEnd = (
    event: NativeSyntheticEvent<NativeScrollEvent>,
  ): void => {
    const nextIndex = Math.round(
      event.nativeEvent.contentOffset.x / carouselWidth,
    );
    setSelectedIndex(Math.min(Math.max(nextIndex, 0), photos.length - 1));
  };

  if (photos.length === 0) {
    return (
      <View>
        <View
          accessibilityLabel="관찰 사진 없음"
          style={[styles.photoFallback, { height: carouselHeight }]}
        >
          <Text style={styles.photoFallbackIcon}>🌿</Text>
          <Text style={styles.photoFallbackText}>등록된 사진이 없습니다.</Text>
        </View>
        <View style={styles.photoMetaRow}>
          <Text style={styles.photoCount}>사진 0장</Text>
        </View>
      </View>
    );
  }

  return (
    <View>
      <FlatList
        data={photos}
        decelerationRate="fast"
        getItemLayout={(
          _data: ArrayLike<ObservationDetailPhotoResponse> | null | undefined,
          index: number,
        ) => ({
          length: carouselWidth,
          offset: carouselWidth * index,
          index,
        })}
        horizontal
        keyExtractor={(photo: ObservationDetailPhotoResponse): string =>
          String(photo.imageIndex)
        }
        onMomentumScrollEnd={handleScrollEnd}
        pagingEnabled
        renderItem={({ item }: { item: ObservationDetailPhotoResponse }) => (
          <Image
            accessibilityLabel={`${getPlantOrganLabel(item.organ)} 촬영 사진`}
            resizeMode="cover"
            source={{ uri: item.imageUrl }}
            style={{ height: carouselHeight, width: carouselWidth }}
          />
        )}
        scrollEnabled={photos.length > 1}
        showsHorizontalScrollIndicator={false}
      />
      <View style={styles.photoMetaRow}>
        <View style={styles.organBadge}>
          <Text style={styles.organBadgeLabel}>촬영 부위</Text>
          <Text style={styles.organBadgeValue}>
            {selectedPhoto ? getPlantOrganLabel(selectedPhoto.organ) : "-"}
          </Text>
        </View>
        <View style={styles.pagination}>
          {photos.map((photo: ObservationDetailPhotoResponse, index: number) => (
            <View
              key={photo.imageIndex}
              style={[
                styles.paginationDot,
                index === selectedIndex ? styles.paginationDotActive : null,
              ]}
            />
          ))}
        </View>
        <Text style={styles.photoCount}>
          {selectedIndex + 1}/{photos.length}
        </Text>
      </View>
    </View>
  );
}

interface ObservationLocationMapProps {
  isMine: boolean;
  isObscured: boolean;
  latitude: number;
  longitude: number;
}

function ObservationLocationMap({
  isMine,
  isObscured,
  latitude,
  longitude,
}: ObservationLocationMapProps): React.JSX.Element {
  const camera = useMemo<Camera>(
    () => ({ latitude, longitude, zoom: DETAIL_MAP_ZOOM }),
    [latitude, longitude],
  );

  return (
    <View style={styles.mapFrame}>
      <NaverMapView
        initialCamera={camera}
        // isRotateGesturesEnabled={false}
        // isScrollGesturesEnabled={false}
        // isShowCompass={false}
        // isShowIndoorLevelPicker={false}
        // isShowLocationButton={false}
        // isShowScaleBar={false}
        // isShowZoomControls={false}
        // isStopGesturesEnabled={false}
        // isTiltGesturesEnabled={false}
        // isZoomGesturesEnabled={false}
        key={`${latitude}-${longitude}`}
        style={styles.map}
      >
        {isObscured && !isMine ? (
          <NaverMapMarkerOverlay
            anchor={{ x: 0.5, y: 1 }}
            height={LOCATION_MARKER_HEIGHT}
            image={OBSCURED_MARKER_IMAGE}
            latitude={latitude}
            longitude={longitude}
            width={LOCATION_MARKER_WIDTH}
          />
        ) : (
          <NaverMapMarkerOverlay latitude={latitude} longitude={longitude} />
        )}
      </NaverMapView>
    </View>
  );
}

export default function ObservationDetailScreen(): React.JSX.Element {
  const parameters = useLocalSearchParams<{
    observationId?: string | string[];
    opinionId?: string | string[];
  }>();
  const observationId: string | null = firstRouteParameter(parameters.observationId);
  const targetOpinionId: string | null = firstRouteParameter(parameters.opinionId);
  const { requestOptionalAuth } = useApiClient();
  const { accessToken } = useAuth();
  const insets = useSafeAreaInsets();
  const requestVersionRef = useRef<number>(0);
  const didShowAccessErrorRef = useRef<boolean>(false);
  const isScreenFocusedRef = useRef<boolean>(false);
  const isMountedRef = useRef<boolean>(true);
  const scrollViewRef = useRef<ScrollView | null>(null);
  const contentSectionOffsetRef = useRef<number | null>(null);
  const communitySectionOffsetRef = useRef<number | null>(null);
  const targetOpinionOffsetRef = useRef<number | null>(null);
  const didScrollToOpinionRef = useRef<boolean>(false);
  const [detail, setDetail] = useState<ObservationDetailResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [error, setError] = useState<string | null>(null);
  const [isUpdatingVisibility, setIsUpdatingVisibility] =
    useState<boolean>(false);
  const [isEditingVisibility, setIsEditingVisibility] = useState<boolean>(false);
  const [draftVisibility, setDraftVisibility] =
    useState<ObservationVisibility>("public");
  const [isDeleting, setIsDeleting] = useState<boolean>(false);
  const [isReportVisible, setIsReportVisible] = useState<boolean>(false);

  useEffect((): (() => void) => {
    isMountedRef.current = true;
    return (): void => {
      isMountedRef.current = false;
    };
  }, []);

  useEffect((): void => {
    targetOpinionOffsetRef.current = null;
    didScrollToOpinionRef.current = false;
    didShowAccessErrorRef.current = false;
  }, [observationId, targetOpinionId]);

  const goBack = useCallback((): void => {
    if (router.canGoBack()) {
      router.back();
    } else {
      router.replace("/(tabs)/map");
    }
  }, []);

  const scrollToTargetOpinion = useCallback((): void => {
    if (!targetOpinionId || didScrollToOpinionRef.current) {
      return;
    }
    const contentSectionOffset = contentSectionOffsetRef.current;
    const communitySectionOffset = communitySectionOffsetRef.current;
    const targetOpinionOffset = targetOpinionOffsetRef.current;
    if (
      contentSectionOffset === null ||
      communitySectionOffset === null ||
      targetOpinionOffset === null
    ) {
      return;
    }
    didScrollToOpinionRef.current = true;
    requestAnimationFrame((): void => {
      scrollViewRef.current?.scrollTo({
        animated: true,
        y: Math.max(
          0,
          contentSectionOffset + communitySectionOffset + targetOpinionOffset - 12,
        ),
      });
    });
  }, [targetOpinionId]);

  const handleContentSectionLayout = (event: LayoutChangeEvent): void => {
    contentSectionOffsetRef.current = event.nativeEvent.layout.y;
    scrollToTargetOpinion();
  };

  const handleCommunitySectionLayout = (event: LayoutChangeEvent): void => {
    communitySectionOffsetRef.current = event.nativeEvent.layout.y;
    scrollToTargetOpinion();
  };

  const handleTargetOpinionLayout = (offsetY: number): void => {
    targetOpinionOffsetRef.current = offsetY;
    scrollToTargetOpinion();
  };

  const loadDetail = useCallback(async (): Promise<void> => {
    if (!observationId) {
      setIsLoading(false);
      setError("관찰 기록을 찾을 수 없습니다.");
      return;
    }

    const requestVersion = ++requestVersionRef.current;
    setIsLoading(true);
    setError(null);
    try {
      const response = await requestOptionalAuth(
        OPTIONAL_AUTHENTICATION_APIS.observationDetail,
        (accessToken) => fetchObservationDetail(accessToken, observationId),
      );
      if (requestVersion === requestVersionRef.current) {
        setDetail(response);
        setDraftVisibility(response.visibility);
        setIsEditingVisibility(false);
        didShowAccessErrorRef.current = false;
      }
    } catch (requestError: unknown) {
      if (requestVersion !== requestVersionRef.current) {
        return;
      }
      const accessMessage =
        requestError instanceof ApiError
          ? getObservationAccessMessage(requestError)
          : null;
      if (accessMessage !== null) {
        setDetail(null);
        setError(null);
        if (!didShowAccessErrorRef.current) {
          didShowAccessErrorRef.current = true;
          Alert.alert("관찰 기록을 표시할 수 없어요", accessMessage, [
            { text: "확인", onPress: goBack },
          ]);
        }
        return;
      }
      setError(
        requestError instanceof ApiError && requestError.status === 404
          ? "관찰 기록을 찾을 수 없습니다."
          : requestError instanceof ApiError
            ? requestError.message
            : "관찰 상세 정보를 불러오지 못했습니다.",
      );
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [goBack, observationId, requestOptionalAuth]);

  useFocusEffect(
    useCallback((): (() => void) => {
      isScreenFocusedRef.current = true;
      void loadDetail();
      return (): void => {
        isScreenFocusedRef.current = false;
        requestVersionRef.current += 1;
      };
    }, [loadDetail]),
  );

  const handleVisibilityAction = async (): Promise<void> => {
    if (!detail?.isMine || !accessToken || isUpdatingVisibility || isDeleting) {
      return;
    }

    if (!isEditingVisibility) {
      setDraftVisibility(detail.visibility);
      setIsEditingVisibility(true);
      return;
    }

    if (draftVisibility === detail.visibility) {
      setIsEditingVisibility(false);
      return;
    }

    setIsUpdatingVisibility(true);
    try {
      await updateObservation(accessToken, detail.observationId, draftVisibility);
      if (!isMountedRef.current) {
        return;
      }
      setDetail((current: ObservationDetailResponse | null) =>
        current
          ? {
              ...current,
              visibility: draftVisibility,
              isInvisible: draftVisibility === "private",
            }
          : current,
      );
      setIsEditingVisibility(false);
    } catch (updateError: unknown) {
      if (!isMountedRef.current) {
        return;
      }
      const message =
        updateError instanceof ApiError
          ? updateError.message
          : "관찰 공개 설정을 변경하지 못했습니다.";
      if (isScreenFocusedRef.current) {
        Alert.alert("설정 변경 실패", message);
      }
    } finally {
      if (isMountedRef.current) {
        setIsUpdatingVisibility(false);
      }
    }
  };

  const confirmDelete = async (): Promise<void> => {
    if (!detail?.isMine || !accessToken || isDeleting) {
      return;
    }

    setIsDeleting(true);
    try {
      await deleteObservation(accessToken, detail.observationId);
      if (isScreenFocusedRef.current) {
        goBack();
      }
    } catch (deleteError: unknown) {
      if (!isMountedRef.current) {
        return;
      }
      const message =
        deleteError instanceof ApiError
          ? deleteError.message
          : "관찰 기록을 삭제하지 못했습니다.";
      if (isScreenFocusedRef.current) {
        Alert.alert("삭제 실패", message);
      }
      setIsDeleting(false);
    }
  };

  const openReport = (): void => {
    if (!accessToken) {
      Alert.alert("로그인이 필요해요", "신고하려면 먼저 로그인해 주세요.", [
        { text: "취소", style: "cancel" },
        {
          text: "로그인",
          onPress: () => observationId && openLogin(`observation:${observationId}`),
        },
      ]);
      return;
    }
    setIsReportVisible(true);
  };

  const requestDelete = (): void => {
    Alert.alert(
      "관찰 기록 삭제",
      "삭제한 관찰 기록은 복구할 수 없습니다. 삭제하시겠어요?",
      [
        { text: "취소", style: "cancel" },
        {
          text: "삭제",
          style: "destructive",
          onPress: (): void => {
            void confirmDelete();
          },
        },
      ],
    );
  };

  const screenInsets = {
    paddingTop: insets.top,
    paddingLeft: insets.left,
    paddingRight: insets.right,
    paddingBottom: insets.bottom,
  };
  const hasVisibilityChanges: boolean = detail !== null
    && draftVisibility !== detail.visibility;
  const visibilityActionLabel: string = !isEditingVisibility
    ? "관찰 기록 설정"
    : hasVisibilityChanges
      ? "설정 적용"
      : "설정 취소";

  return (
    <View style={[styles.container, screenInsets]}>
      <View style={styles.topBar}>
        <Pressable
          accessibilityLabel="이전 화면으로 돌아가기"
          accessibilityRole="button"
          onPress={goBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed ? styles.pressed : null,
          ]}
        >
          <Text style={styles.backButtonText}>‹</Text>
        </Pressable>
        <Text numberOfLines={1} style={styles.topBarTitle}>
          관찰 상세
        </Text>
        {detail && !detail.isMine ? (
          <Pressable
            accessibilityLabel="관찰 기록 신고"
            accessibilityRole="button"
            onPress={openReport}
            style={styles.topBarAction}
          >
            <Text style={styles.reportText}>신고</Text>
          </Pressable>
        ) : (
          <View style={styles.topBarSpacer} />
        )}
      </View>

      {isLoading && detail === null ? (
        <View style={styles.centeredState}>
          <ActivityIndicator color="#287A3F" size="large" />
          <Text style={styles.stateDescription}>관찰 기록을 불러오고 있어요.</Text>
        </View>
      ) : null}

      {!isLoading && error && detail === null ? (
        <View style={styles.centeredState}>
          <Text style={styles.stateTitle}>상세 정보를 표시할 수 없어요</Text>
          <Text style={styles.stateDescription}>{error}</Text>
          {observationId ? (
            <Pressable onPress={() => void loadDetail()} style={styles.primaryButton}>
              <Text style={styles.primaryButtonText}>다시 시도</Text>
            </Pressable>
          ) : null}
          <Pressable onPress={goBack} style={styles.secondaryButton}>
            <Text style={styles.secondaryButtonText}>지도로 돌아가기</Text>
          </Pressable>
        </View>
      ) : null}

      {detail ? (
        <ScrollView
          contentContainerStyle={styles.scrollContent}
          ref={scrollViewRef}
          showsVerticalScrollIndicator={false}
        >
          <PhotoCarousel photos={detail.photos} />

          <View onLayout={handleContentSectionLayout} style={styles.contentSection}>
            <View style={styles.speciesSection}>
              <Text style={styles.speciesName}>{detail.speciesName}</Text>
              {shouldShowScientificName(detail) ? (
                <Text style={styles.scientificName}>{detail.scientificName}</Text>
              ) : null}
            </View>

            <View style={styles.metadataCard}>
              <View style={styles.metadataItem}>
                <Text style={styles.metadataLabel}>촬영자</Text>
                <ProfileIdentity
                  nickname={detail.observerNickname}
                  thumbnailUrl={detail.observerThumbnailUrl}
                  userId={detail.observerId}
                />
              </View>
              <View style={styles.metadataDivider} />
              <View style={styles.metadataItem}>
                <Text style={styles.metadataLabel}>촬영 일시</Text>
                <Text style={styles.metadataValue}>
                  {formatLocalDateTime(detail.capturedAt)}
                </Text>
              </View>
              <View style={styles.metadataDivider} />
              <View style={styles.metadataItem}>
                <Text style={styles.metadataLabel}>위치 정보</Text>
                <Text style={styles.metadataValue}>
                  {detail.visibility === "obscured" && !detail.isMine
                    ? "흐림 처리된 위치"
                    : "관찰 위치"}
                </Text>
              </View>
            </View>
            {detail.isMine ? (
              <View style={styles.managementSection}>
                <Text style={styles.sectionTitle}>관찰 관리</Text>
                <View style={styles.visibilityField}>
                  <Text style={styles.visibilityLabel}>공개 설정</Text>
                  <ObservationVisibilitySelector
                    disabled={!isEditingVisibility || isUpdatingVisibility || isDeleting}
                    onChange={(visibility: ObservationVisibility): void => {
                      setDraftVisibility(visibility);
                    }}
                    value={draftVisibility}
                  />
                </View>
                <View style={styles.managementActionRow}>
                  <Pressable
                    accessibilityLabel={visibilityActionLabel}
                    accessibilityRole="button"
                    disabled={isUpdatingVisibility || isDeleting}
                    onPress={() => {
                      void handleVisibilityAction();
                    }}
                    style={({ pressed }) => [
                      styles.managementActionButton,
                      styles.settingButton,
                      hasVisibilityChanges ? styles.settingApplyButton : null,
                      pressed ? styles.pressed : null,
                      isUpdatingVisibility || isDeleting ? styles.buttonDisabled : null,
                    ]}
                  >
                    {isUpdatingVisibility ? (
                      <ActivityIndicator
                        color={hasVisibilityChanges ? "#FFFFFF" : "#287A3F"}
                        size="small"
                      />
                    ) : (
                      <Text
                        style={[
                          styles.settingButtonText,
                          hasVisibilityChanges ? styles.settingApplyButtonText : null,
                        ]}
                      >
                        {visibilityActionLabel}
                      </Text>
                    )}
                  </Pressable>
                  <Pressable
                    accessibilityLabel="관찰 기록 삭제"
                    accessibilityRole="button"
                    disabled={isUpdatingVisibility || isDeleting}
                    onPress={requestDelete}
                    style={({ pressed }) => [
                      styles.managementActionButton,
                      styles.deleteButton,
                      pressed ? styles.pressed : null,
                      isUpdatingVisibility || isDeleting ? styles.buttonDisabled : null,
                    ]}
                  >
                    {isDeleting ? (
                      <ActivityIndicator color="#B42318" size="small" />
                    ) : (
                      <Text style={styles.deleteButtonText}>관찰 기록 삭제</Text>
                    )}
                  </Pressable>
                </View>
              </View>
            ) : null}
            {detail.aiIdentification ? (
              <AiIdentificationSection
                identification={detail.aiIdentification}
              />
            ) : null}

            <View onLayout={handleCommunitySectionLayout}>
              <CommunityIdentificationSection
                key={detail.observationId}
                observationId={detail.observationId}
                onTargetOpinionLayout={handleTargetOpinionLayout}
                targetOpinionId={targetOpinionId ?? undefined}
              />
            </View>

            <View style={styles.locationSection}>
              <Text style={styles.sectionTitle}>발견 위치</Text>
              {detail.visibility === "obscured" ? (
                <Text style={styles.obscuredLocationNotice}>
                  {detail.isMine
                    ? "위치 흐림 공개 중 · 나에게는 정확한 위치가 표시됩니다."
                    : "흐림 처리된 위치 · 실제 위치 주변 4km × 4km 범위 내 임의 표시"}
                </Text>
              ) : null}
              <ObservationLocationMap
                isMine={detail.isMine}
                isObscured={detail.visibility === "obscured"}
                latitude={detail.latitude}
                longitude={detail.longitude}
              />
            </View>
          </View>
        </ScrollView>
      ) : null}
      {accessToken && detail && !detail.isMine ? (
        <ReportDialog
          accessToken={accessToken}
          onClose={() => setIsReportVisible(false)}
          targetId={detail.observationId}
          targetLabel="관찰 기록"
          targetType="OBSERVATION"
          visible={isReportVisible}
        />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, backgroundColor: "#F3F6F3" },
  topBar: {
    minHeight: 56,
    flexDirection: "row",
    alignItems: "center",
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DCE5DD",
    backgroundColor: "#FFFFFF",
  },
  backButton: {
    width: 56,
    height: 56,
    alignItems: "center",
    justifyContent: "center",
  },
  backButtonText: { color: "#18351F", fontSize: 38, lineHeight: 42 },
  topBarTitle: {
    flex: 1,
    color: "#18351F",
    fontSize: 17,
    fontWeight: "800",
    textAlign: "center",
  },
  topBarSpacer: { width: 56 },
  topBarAction: { width: 56, height: 56, alignItems: "center", justifyContent: "center" },
  reportText: { color: "#A53A32", fontSize: 13, fontWeight: "800" },
  pressed: { opacity: 0.55 },
  centeredState: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 12,
    paddingHorizontal: 28,
  },
  stateTitle: { color: "#18351F", fontSize: 20, fontWeight: "800" },
  stateDescription: {
    color: "#66736A",
    fontSize: 14,
    lineHeight: 21,
    textAlign: "center",
  },
  primaryButton: {
    marginTop: 4,
    borderRadius: 12,
    paddingHorizontal: 20,
    paddingVertical: 12,
    backgroundColor: "#287A3F",
  },
  primaryButtonText: { color: "#FFFFFF", fontWeight: "800" },
  secondaryButton: { paddingHorizontal: 20, paddingVertical: 10 },
  secondaryButtonText: { color: "#4F7158", fontWeight: "700" },
  scrollContent: { paddingBottom: 36 },
  photoFallback: {
    alignItems: "center",
    justifyContent: "center",
    gap: 10,
    backgroundColor: "#E2EAE3",
  },
  photoFallbackIcon: { fontSize: 64 },
  photoFallbackText: { color: "#66736A", fontSize: 14, fontWeight: "700" },
  photoMetaRow: {
    minHeight: 52,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    gap: 12,
    paddingHorizontal: 20,
    backgroundColor: "#FFFFFF",
  },
  organBadge: {
    flexDirection: "row",
    alignItems: "center",
    gap: 6,
    borderRadius: 14,
    paddingHorizontal: 10,
    paddingVertical: 6,
    backgroundColor: "#E4F2E7",
  },
  organBadgeLabel: { color: "#64806B", fontSize: 11, fontWeight: "600" },
  organBadgeValue: { color: "#287A3F", fontSize: 12, fontWeight: "800" },
  pagination: {
    flex: 1,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
    gap: 6,
  },
  paginationDot: {
    width: 6,
    height: 6,
    borderRadius: 3,
    backgroundColor: "#C9D4CB",
  },
  paginationDotActive: { width: 18, backgroundColor: "#287A3F" },
  photoCount: { minWidth: 34, color: "#66736A", fontSize: 12, textAlign: "right" },
  contentSection: { gap: 24, paddingHorizontal: 20, paddingTop: 24 },
  speciesSection: { gap: 5 },
  speciesName: { color: "#18351F", fontSize: 30, fontWeight: "800" },
  scientificName: {
    color: "#66736A",
    fontSize: 15,
    fontStyle: "italic",
  },
  metadataCard: {
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DCE7DE",
    borderRadius: 16,
    backgroundColor: "#FFFFFF",
  },
  metadataItem: { gap: 5, paddingHorizontal: 16, paddingVertical: 15 },
  metadataLabel: { color: "#718077", fontSize: 12, fontWeight: "600" },
  metadataValue: { color: "#23442B", fontSize: 15, fontWeight: "800" },
  metadataDivider: { height: 1, backgroundColor: "#E7EDE8" },
  managementSection: { gap: 10 },
  visibilityField: {
    width: "100%",
    gap: 10,
    borderWidth: 1,
    borderColor: "#E0E7E1",
    borderRadius: 14,
    padding: 16,
    backgroundColor: "#FFFFFF",
  },
  visibilityLabel: { color: "#252D27", fontSize: 15, fontWeight: "700" },
  managementActionRow: { flexDirection: "row", gap: 10 },
  managementActionButton: {
    minHeight: 48,
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 1,
    borderRadius: 12,
    paddingHorizontal: 12,
  },
  settingButton: { borderColor: "#8AB596", backgroundColor: "#F3F8F3" },
  settingApplyButton: { borderColor: "#287A3F", backgroundColor: "#287A3F" },
  settingButtonText: { color: "#287A3F", fontSize: 14, fontWeight: "800" },
  settingApplyButtonText: { color: "#FFFFFF" },
  deleteButton: {
    borderColor: "#FDA29B",
    backgroundColor: "#FFF6F5",
  },
  deleteButtonText: { color: "#B42318", fontSize: 14, fontWeight: "800" },
  buttonDisabled: { opacity: 0.55 },
  aiSection: { gap: 10 },
  aiCard: {
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DCE7DE",
    borderRadius: 16,
    padding: 16,
    backgroundColor: "#FFFFFF",
  },
  aiSummaryHeader: {
    flexDirection: "row",
    alignItems: "flex-start",
    justifyContent: "space-between",
    gap: 12,
  },
  aiSummaryNames: { flex: 1, gap: 3 },
  aiSpeciesName: { color: "#23442B", fontSize: 18, fontWeight: "800" },
  aiScientificName: { color: "#718077", fontSize: 13, fontStyle: "italic" },
  confidenceText: { color: "#287A3F", fontSize: 20, fontWeight: "800" },
  badgeRow: { flexDirection: "row", flexWrap: "wrap", gap: 6, marginTop: 9 },
  selectedBadge: {
    borderRadius: 10,
    paddingHorizontal: 8,
    paddingVertical: 4,
    backgroundColor: "#E4F2E7",
  },
  selectedBadgeText: { color: "#287A3F", fontSize: 11, fontWeight: "800" },
  rankBadge: {
    borderRadius: 10,
    paddingHorizontal: 8,
    paddingVertical: 4,
    backgroundColor: "#EEF0F8",
  },
  rankBadgeText: { color: "#4D5C91", fontSize: 11, fontWeight: "800" },
  expandButton: {
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
    marginTop: 14,
    borderTopWidth: 1,
    borderTopColor: "#E7EDE8",
    paddingTop: 13,
  },
  expandButtonText: { color: "#355C40", fontSize: 14, fontWeight: "800" },
  expandButtonIcon: { color: "#55705D", fontSize: 18, fontWeight: "800" },
  candidateList: { marginTop: 4 },
  candidateDivider: { height: 1, backgroundColor: "#EEF2EF" },
  candidateRow: {
    flexDirection: "row",
    alignItems: "flex-start",
    gap: 10,
    paddingVertical: 13,
  },
  candidateRank: {
    width: 22,
    color: "#718077",
    fontSize: 13,
    fontWeight: "800",
    textAlign: "center",
  },
  candidateNames: { flex: 1, gap: 2 },
  candidateSpeciesName: { color: "#23442B", fontSize: 14, fontWeight: "800" },
  candidateScientificName: {
    color: "#718077",
    fontSize: 12,
    fontStyle: "italic",
  },
  candidateConfidence: { color: "#287A3F", fontSize: 14, fontWeight: "800" },
  aiInfoBox: {
    gap: 4,
    marginTop: 6,
    borderRadius: 12,
    padding: 12,
    backgroundColor: "#F4F7F4",
  },
  aiDisclaimer: { color: "#718077", fontSize: 11, lineHeight: 17 },
  locationSection: { gap: 10 },
  obscuredLocationNotice: {
    color: "#287A3F",
    fontSize: 12,
    fontWeight: "700",
    lineHeight: 18,
  },
  sectionTitle: { color: "#18351F", fontSize: 20, fontWeight: "800" },
  mapFrame: {
    height: MAP_HEIGHT,
    overflow: "hidden",
    borderWidth: 1,
    borderColor: "#DCE7DE",
    borderRadius: 18,
    backgroundColor: "#E2EAE3",
  },
  map: { flex: 1 },
});
