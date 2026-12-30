import { ApiError } from "@/api/client";
import { router } from "expo-router";
import { useCallback, useEffect, useRef, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  type LayoutChangeEvent,
  Pressable,
  StyleSheet,
  Text,
  TextInput,
  View,
} from "react-native";

import {
  createCommunityIdentificationOpinion,
  deleteCommunityIdentificationOpinion,
  fetchCommunityIdentificationOpinions,
  type CommunityIdentificationAggregateResponse,
  type CommunityIdentificationOpinionResponse,
  type CommunityIdentificationOpinionsResponse,
  updateCommunityIdentificationOpinion,
} from "@/api/observations";
import type { UnlockedChallengeResponse } from "@/api/challenges";
import { autocompleteTaxa, type TaxonResponse } from "@/api/taxa";
import {
  OPTIONAL_AUTHENTICATION_APIS,
  useApiClient,
} from "@/api/useApiClient";
import { shouldShowScientificName } from "@/domain/speciesName";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { useAuthenticationNavigation } from "@/features/auth/navigation";
import { ChallengeUnlockModal } from "@/features/challenges/components/ChallengeUnlockModal";
import { ReportDialog } from "@/features/moderation/ReportDialog";
import { ProfileIdentity } from "@/features/profile/components/ProfileIdentity";
import { formatLocalDateTime } from "@/utils/dateTime";

const SEARCH_DEBOUNCE_MS = 500;
const DESCRIPTION_MAX_LENGTH = 500;
const COLLAPSED_AGGREGATE_COUNT = 3;

interface CommunityIdentificationSectionProps {
  onTargetOpinionLayout?: (offsetY: number) => void;
  observationId: string;
  targetOpinionId?: string;
}

function mergeOpinions(
  current: CommunityIdentificationOpinionResponse[],
  next: CommunityIdentificationOpinionResponse[],
): CommunityIdentificationOpinionResponse[] {
  const byId = new Map<string, CommunityIdentificationOpinionResponse>();
  [...current, ...next].forEach(
    (opinion: CommunityIdentificationOpinionResponse): void => {
      byId.set(opinion.opinionId, opinion);
    },
  );
  return Array.from(byId.values());
}

export function CommunityIdentificationSection({
  onTargetOpinionLayout,
  observationId,
  targetOpinionId,
}: CommunityIdentificationSectionProps): React.JSX.Element {
  const { accessToken, isAuthenticated } = useAuth();
  const { openProtectedRoute } = useAuthenticationNavigation();
  const { requestOptionalAuth } = useApiClient();
  const requestVersionRef = useRef<number>(0);
  const loadingMoreRef = useRef<boolean>(false);
  const searchVersionRef = useRef<number>(0);
  const opinionListOffsetRef = useRef<number | null>(null);
  const targetOpinionOffsetRef = useRef<number | null>(null);
  const reportedTargetRef = useRef<boolean>(false);
  const lastAutoLoadedCursorRef = useRef<string | null>(null);
  const [data, setData] =
    useState<CommunityIdentificationOpinionsResponse | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [isLoadingMore, setIsLoadingMore] = useState<boolean>(false);
  const [isSaving, setIsSaving] = useState<boolean>(false);
  const [error, setError] = useState<string | null>(null);
  const [isExpanded, setIsExpanded] = useState<boolean>(false);
  const [isEditing, setIsEditing] = useState<boolean>(false);
  const [query, setQuery] = useState<string>("");
  const [selectedTaxon, setSelectedTaxon] = useState<TaxonResponse | null>(null);
  const [suggestions, setSuggestions] = useState<TaxonResponse[]>([]);
  const [isSearching, setIsSearching] = useState<boolean>(false);
  const [searchError, setSearchError] = useState<string | null>(null);
  const [description, setDescription] = useState<string>("");
  const [unlockedChallenges, setUnlockedChallenges] =
    useState<UnlockedChallengeResponse[]>([]);
  const [reportingOpinionId, setReportingOpinionId] = useState<string | null>(null);

  const reportTargetOpinionLayout = useCallback((): void => {
    if (!onTargetOpinionLayout || reportedTargetRef.current) {
      return;
    }
    const opinionListOffset = opinionListOffsetRef.current;
    const targetOpinionOffset = targetOpinionOffsetRef.current;
    if (opinionListOffset === null || targetOpinionOffset === null) {
      return;
    }
    reportedTargetRef.current = true;
    onTargetOpinionLayout(opinionListOffset + targetOpinionOffset);
  }, [onTargetOpinionLayout]);

  useEffect((): void => {
    targetOpinionOffsetRef.current = null;
    reportedTargetRef.current = false;
    lastAutoLoadedCursorRef.current = null;
  }, [observationId, targetOpinionId]);

  const handleOpinionListLayout = (event: LayoutChangeEvent): void => {
    opinionListOffsetRef.current = event.nativeEvent.layout.y;
    reportTargetOpinionLayout();
  };

  const handleTargetOpinionCardLayout = (event: LayoutChangeEvent): void => {
    targetOpinionOffsetRef.current = event.nativeEvent.layout.y;
    reportTargetOpinionLayout();
  };

  const requestOpinions = useCallback(
    (cursor?: string): Promise<CommunityIdentificationOpinionsResponse> =>
      requestOptionalAuth(
        OPTIONAL_AUTHENTICATION_APIS.communityIdentificationOpinions,
        (optionalAccessToken) =>
          fetchCommunityIdentificationOpinions(
            optionalAccessToken,
            observationId,
            cursor,
          ),
      ),
    [observationId, requestOptionalAuth],
  );

  const load = useCallback(async (): Promise<void> => {
    const requestVersion = ++requestVersionRef.current;
    loadingMoreRef.current = false;
    setIsLoadingMore(false);
    setIsLoading(true);
    setError(null);
    try {
      const response = await requestOpinions();
      if (requestVersion === requestVersionRef.current) {
        setData(response);
      }
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "커뮤니티 의견를 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        setIsLoading(false);
      }
    }
  }, [requestOpinions]);

  useEffect((): (() => void) => {
    let active: boolean = true;
    void Promise.resolve().then((): Promise<void> | undefined => active ? load() : undefined);
    return (): void => {
      active = false;
      requestVersionRef.current += 1;
    };
  }, [load]);

  useEffect((): (() => void) | undefined => {
    const normalized = query.trim();
    if (selectedTaxon || normalized.length < 1) {
      return undefined;
    }
    const searchVersion = ++searchVersionRef.current;
    const timeout = setTimeout((): void => {
      void autocompleteTaxa(normalized)
        .then((results: TaxonResponse[]): void => {
          if (searchVersion === searchVersionRef.current) {
            setSuggestions(results);
          }
        })
        .catch((requestError: unknown): void => {
          if (searchVersion === searchVersionRef.current) {
            setSearchError(
              requestError instanceof ApiError
                ? requestError.message
                : "종을 검색하지 못했습니다.",
            );
          }
        })
        .finally((): void => {
          if (searchVersion === searchVersionRef.current) {
            setIsSearching(false);
          }
        });
    }, SEARCH_DEBOUNCE_MS);
    return (): void => {
      clearTimeout(timeout);
      searchVersionRef.current += 1;
    };
  }, [query, selectedTaxon]);

  const resetForm = (): void => {
    setIsEditing(false);
    setQuery("");
    setSelectedTaxon(null);
    setSuggestions([]);
    setDescription("");
    setSearchError(null);
  };

  const beginEditing = (): void => {
    if (!data?.myOpinion) {
      return;
    }
    const opinion = data.myOpinion;
    setSelectedTaxon({
      taxonId: opinion.taxonId,
      koreanName: opinion.koreanName,
      englishName: opinion.englishName,
      scientificName: opinion.scientificName,
      speciesName: opinion.speciesName,
    });
    setQuery(opinion.speciesName);
    setDescription(opinion.description ?? "");
    setIsEditing(true);
  };

  const changeQuery = (value: string): void => {
    setQuery(value);
    setSuggestions([]);
    setSearchError(null);
    if (selectedTaxon && value !== selectedTaxon.speciesName) {
      setSelectedTaxon(null);
    }
    setIsSearching(value.trim().length >= 1);
  };

  const chooseTaxon = (taxon: TaxonResponse): void => {
    setSelectedTaxon(taxon);
    setQuery(taxon.speciesName);
    setSuggestions([]);
    setSearchError(null);
    setIsSearching(false);
  };

  const save = async (): Promise<void> => {
    if (!accessToken || !selectedTaxon || isSaving) {
      return;
    }
    setIsSaving(true);
    setError(null);
    try {
      let newlyUnlocked: UnlockedChallengeResponse[] = [];
      if (data?.myOpinion && isEditing) {
        await updateCommunityIdentificationOpinion({
          accessToken,
          observationId,
          opinionId: data.myOpinion.opinionId,
          taxonId: selectedTaxon.taxonId,
          description,
        });
      } else {
        const activityResponse = await createCommunityIdentificationOpinion({
          accessToken,
          observationId,
          taxonId: selectedTaxon.taxonId,
          description,
        });
        newlyUnlocked = activityResponse.challengeUpdates.newlyUnlocked;
      }
      resetForm();
      await load();
      setUnlockedChallenges(newlyUnlocked);
    } catch (requestError: unknown) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : "커뮤니티 의견을 저장하지 못했습니다.",
      );
    } finally {
      setIsSaving(false);
    }
  };

  const confirmDelete = (): void => {
    const opinion = data?.myOpinion;
    if (!accessToken || !opinion) {
      return;
    }
    Alert.alert("커뮤니티 의견 삭제", "작성한 커뮤니티 의견을 삭제할까요?", [
      { text: "취소", style: "cancel" },
      {
        text: "삭제",
        style: "destructive",
        onPress: (): void => {
          setIsSaving(true);
          void deleteCommunityIdentificationOpinion(
            accessToken,
            observationId,
            opinion.opinionId,
          )
            .then(async (): Promise<void> => {
              resetForm();
              await load();
            })
            .catch((requestError: unknown): void => {
              setError(
                requestError instanceof ApiError
                  ? requestError.message
                  : "커뮤니티 의견을 삭제하지 못했습니다.",
              );
            })
            .finally((): void => setIsSaving(false));
        },
      },
    ]);
  };

  const loadMore = useCallback(async (cursor: string): Promise<void> => {
    if (isLoading || loadingMoreRef.current) {
      return;
    }
    const requestVersion: number = requestVersionRef.current;
    loadingMoreRef.current = true;
    setIsLoadingMore(true);
    try {
      const response = await requestOpinions(cursor);
      if (requestVersion !== requestVersionRef.current) {
        return;
      }
      setData((current: CommunityIdentificationOpinionsResponse | null) =>
        current
          ? {
              ...response,
              opinions: mergeOpinions(current.opinions, response.opinions),
            }
          : response,
      );
    } catch (requestError: unknown) {
      if (requestVersion === requestVersionRef.current) {
        setError(
          requestError instanceof ApiError
            ? requestError.message
            : "커뮤니티 의견을 더 불러오지 못했습니다.",
        );
      }
    } finally {
      if (requestVersion === requestVersionRef.current) {
        loadingMoreRef.current = false;
        setIsLoadingMore(false);
      }
    }
  }, [isLoading, requestOpinions]);

  const isTargetOpinionLoaded: boolean = targetOpinionId
    ? (data?.opinions.some(
        (opinion: CommunityIdentificationOpinionResponse): boolean =>
          opinion.opinionId === targetOpinionId,
      ) ?? false)
    : true;

  useEffect((): void => {
    const nextCursor = data?.nextCursor ?? null;
    if (
      !targetOpinionId ||
      isTargetOpinionLoaded ||
      !nextCursor ||
      isLoadingMore ||
      lastAutoLoadedCursorRef.current === nextCursor
    ) {
      return;
    }
    lastAutoLoadedCursorRef.current = nextCursor;
    void loadMore(nextCursor);
  }, [
    data?.nextCursor,
    isLoadingMore,
    isTargetOpinionLoaded,
    loadMore,
    targetOpinionId,
  ]);

  const visibleAggregates = isExpanded
    ? (data?.aggregates ?? [])
    : (data?.aggregates ?? []).slice(0, COLLAPSED_AGGREGATE_COUNT);

  return (
    <View style={styles.section}>
      <Text style={styles.sectionTitle}>커뮤니티 의견</Text>
      <View style={styles.summaryCard}>
        {isLoading && data === null ? (
          <ActivityIndicator color="#287A3F" />
        ) : data && data.totalOpinionCount > 0 ? (
          <>
            <Text style={styles.summaryText}>
              {data.totalOpinionCount}명이 {data.speciesCount}종을 선택했어요
            </Text>
            {visibleAggregates.map(
              (aggregate: CommunityIdentificationAggregateResponse) => (
                <View key={aggregate.taxonId} style={styles.aggregateRow}>
                  <View style={styles.aggregateNames}>
                    <View style={styles.nameBadgeRow}>
                      <Text style={styles.aggregateName}>{aggregate.speciesName}</Text>
                      {aggregate.top ? (
                        <View style={styles.topBadge}>
                          <Text style={styles.topBadgeText}>가장 많은 의견</Text>
                        </View>
                      ) : null}
                    </View>
                    {shouldShowScientificName(aggregate) ? (
                      <Text style={styles.scientificName}>
                        {aggregate.scientificName}
                      </Text>
                    ) : null}
                  </View>
                  <Text style={styles.aggregateCount}>
                    {aggregate.opinionCount}명 · {Math.round(aggregate.percentage * 100)}%
                  </Text>
                </View>
              ),
            )}
            {data.aggregates.length > COLLAPSED_AGGREGATE_COUNT ? (
              <Pressable onPress={() => setIsExpanded((current) => !current)}>
                <Text style={styles.textButton}>
                  {isExpanded ? "분포 접기" : "전체 종 분포 보기"}
                </Text>
              </Pressable>
            ) : null}
          </>
        ) : (
          <Text style={styles.emptyText}>아직 등록된 커뮤니티 의견이 없습니다.</Text>
        )}
      </View>

      {!isAuthenticated ? (
        <Pressable
          onPress={() =>
            openProtectedRoute(`observation:${observationId}`)
          }
          style={styles.primaryButton}
        >
          <Text style={styles.primaryButtonText}>로그인하고 이름 제안하기</Text>
        </Pressable>
      ) : data?.myOpinion && !isEditing ? (
        <View style={styles.myOpinionCard}>
          <Text style={styles.cardEyebrow}>내 커뮤니티 의견</Text>
          <OpinionContent opinion={data.myOpinion} />
          <View style={styles.actionRow}>
            <Pressable onPress={beginEditing} style={styles.secondaryButton}>
              <Text style={styles.secondaryButtonText}>수정</Text>
            </Pressable>
            <Pressable onPress={confirmDelete} style={styles.deleteButton}>
              <Text style={styles.deleteButtonText}>삭제</Text>
            </Pressable>
          </View>
        </View>
      ) : isAuthenticated ? (
        <View style={styles.formCard}>
          <Text style={styles.cardEyebrow}>
            {isEditing ? "내 의견 수정" : "이 식물의 이름 제안하기"}
          </Text>
          <TextInput
            autoCapitalize="none"
            autoCorrect={false}
            onChangeText={changeQuery}
            placeholder="한국어명, 영어명 또는 학명 검색"
            style={styles.input}
            value={query}
          />
          {isSearching ? <ActivityIndicator color="#287A3F" size="small" /> : null}
          {searchError ? <Text style={styles.errorText}>{searchError}</Text> : null}
          {suggestions.length > 0 ? (
            <View style={styles.suggestionList}>
              {suggestions.map((taxon: TaxonResponse) => (
                <Pressable
                  key={taxon.taxonId}
                  onPress={() => chooseTaxon(taxon)}
                  style={styles.suggestionRow}
                >
                  <Text style={styles.suggestionName}>{taxon.speciesName}</Text>
                  {shouldShowScientificName(taxon) ? (
                    <Text style={styles.scientificName}>{taxon.scientificName}</Text>
                  ) : null}
                </Pressable>
              ))}
            </View>
          ) : null}
          {selectedTaxon ? (
            <Text style={styles.selectedText}>선택됨 · {selectedTaxon.speciesName}</Text>
          ) : null}
          <TextInput
            maxLength={DESCRIPTION_MAX_LENGTH}
            multiline
            onChangeText={setDescription}
            placeholder="왜 이 식물이라고 생각하나요? (선택)"
            style={[styles.input, styles.descriptionInput]}
            textAlignVertical="top"
            value={description}
          />
          <Text style={styles.characterCount}>
            {description.length}/{DESCRIPTION_MAX_LENGTH}
          </Text>
          <View style={styles.actionRow}>
            {isEditing ? (
              <Pressable onPress={resetForm} style={styles.secondaryButton}>
                <Text style={styles.secondaryButtonText}>취소</Text>
              </Pressable>
            ) : null}
            <Pressable
              disabled={!selectedTaxon || isSaving}
              onPress={() => void save()}
              style={[
                styles.primaryButton,
                !selectedTaxon || isSaving ? styles.disabled : null,
              ]}
            >
              <Text style={styles.primaryButtonText}>
                {isSaving ? "저장 중..." : isEditing ? "수정 완료" : "의견 등록"}
              </Text>
            </Pressable>
          </View>
        </View>
      ) : null}

      {error ? <Text style={styles.errorText}>{error}</Text> : null}
      {(data?.opinions.length ?? 0) > 0 ? (
        <View onLayout={handleOpinionListLayout} style={styles.opinionList}>
          <Text style={styles.listTitle}>커뮤니티 의견</Text>
          {data?.opinions.map((opinion: CommunityIdentificationOpinionResponse) => (
            <View
              key={opinion.opinionId}
              onLayout={
                opinion.opinionId === targetOpinionId
                  ? handleTargetOpinionCardLayout
                  : undefined
              }
              style={styles.opinionCard}
            >
              <OpinionContent
                onReport={
                  opinion.mine
                    ? undefined
                    : () => {
                        if (!accessToken) {
                          openProtectedRoute(`observation:${observationId}`);
                          return;
                        }
                        setReportingOpinionId(opinion.opinionId);
                      }
                }
                opinion={opinion}
              />
            </View>
          ))}
          {data?.nextCursor ? (
            <Pressable
              disabled={isLoadingMore}
              onPress={() => {
                if (data?.nextCursor) {
                  void loadMore(data.nextCursor);
                }
              }}
              style={styles.secondaryButton}
            >
              <Text style={styles.secondaryButtonText}>
                {isLoadingMore ? "불러오는 중..." : "커뮤니티 의견 더보기"}
              </Text>
            </Pressable>
          ) : null}
        </View>
      ) : null}
      <ChallengeUnlockModal
        challenges={unlockedChallenges}
        onContinue={() => setUnlockedChallenges([])}
        onViewChallenges={() => {
          setUnlockedChallenges([]);
          router.push("/challenges");
        }}
      />
      {accessToken && reportingOpinionId ? (
        <ReportDialog
          accessToken={accessToken}
          onClose={() => setReportingOpinionId(null)}
          targetId={reportingOpinionId}
          targetLabel="커뮤니티 의견"
          targetType="IDENTIFICATION_OPINION"
          visible
        />
      ) : null}
    </View>
  );
}

function OpinionContent({
  onReport,
  opinion,
}: {
  onReport?: () => void;
  opinion: CommunityIdentificationOpinionResponse;
}): React.JSX.Element {
  return (
    <View style={styles.opinionContent}>
      <View style={styles.opinionHeader}>
        <View style={styles.aggregateNames}>
          <Text style={styles.opinionName}>{opinion.speciesName}</Text>
          {shouldShowScientificName(opinion) ? (
            <Text style={styles.scientificName}>{opinion.scientificName}</Text>
          ) : null}
        </View>
        <ProfileIdentity
          nickname={opinion.identifierNickname}
          thumbnailUrl={opinion.identifierThumbnailUrl}
          userId={opinion.identifierId}
        />
      </View>
      {opinion.description ? (
        <Text style={styles.description}>{opinion.description}</Text>
      ) : null}
      <View style={styles.opinionFooter}>
        <Text style={styles.timestamp}>
          {formatLocalDateTime(opinion.createdAt)}
          {opinion.edited
            ? ` · 수정됨 ${formatLocalDateTime(opinion.updatedAt)}`
            : ""}
        </Text>
        {onReport ? (
          <Pressable
            accessibilityLabel="커뮤니티 의견 신고"
            accessibilityRole="button"
            onPress={onReport}
            style={styles.opinionReportButton}
          >
            <Text style={styles.opinionReportText}>신고</Text>
          </Pressable>
        ) : null}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  section: { gap: 10 },
  sectionTitle: { color: "#18351F", fontSize: 20, fontWeight: "800" },
  summaryCard: {
    gap: 12,
    borderWidth: 1,
    borderColor: "#DCE7DE",
    borderRadius: 16,
    padding: 16,
    backgroundColor: "#FFFFFF",
  },
  summaryText: { color: "#355C40", fontSize: 14, fontWeight: "800" },
  emptyText: { color: "#718077", fontSize: 14, textAlign: "center" },
  aggregateRow: { flexDirection: "row", alignItems: "center", gap: 12 },
  aggregateNames: { flex: 1, gap: 2 },
  nameBadgeRow: { flexDirection: "row", alignItems: "center", flexWrap: "wrap", gap: 6 },
  aggregateName: { color: "#23442B", fontSize: 15, fontWeight: "800" },
  aggregateCount: { color: "#287A3F", fontSize: 13, fontWeight: "800" },
  scientificName: { color: "#718077", fontSize: 12, fontStyle: "italic" },
  topBadge: { borderRadius: 9, paddingHorizontal: 7, paddingVertical: 3, backgroundColor: "#E4F2E7" },
  topBadgeText: { color: "#287A3F", fontSize: 10, fontWeight: "800" },
  textButton: { color: "#287A3F", fontSize: 13, fontWeight: "800", textAlign: "center" },
  formCard: { gap: 10, borderRadius: 16, padding: 16, backgroundColor: "#FFFFFF" },
  myOpinionCard: { gap: 10, borderWidth: 1, borderColor: "#A9CFB3", borderRadius: 16, padding: 16, backgroundColor: "#F8FCF9" },
  cardEyebrow: { color: "#4F7158", fontSize: 12, fontWeight: "800" },
  input: { minHeight: 46, borderWidth: 1, borderColor: "#D7E2D9", borderRadius: 12, paddingHorizontal: 12, backgroundColor: "#FFFFFF", color: "#18351F", fontSize: 14 },
  descriptionInput: { minHeight: 96, paddingTop: 12, paddingBottom: 12 },
  characterCount: { color: "#718077", fontSize: 11, textAlign: "right" },
  suggestionList: { overflow: "hidden", borderWidth: 1, borderColor: "#D7E2D9", borderRadius: 12 },
  suggestionRow: { gap: 2, paddingHorizontal: 12, paddingVertical: 10, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: "#E7EDE8", backgroundColor: "#FFFFFF" },
  suggestionName: { color: "#23442B", fontSize: 14, fontWeight: "800" },
  selectedText: { color: "#287A3F", fontSize: 12, fontWeight: "800" },
  actionRow: { flexDirection: "row", justifyContent: "flex-end", gap: 8 },
  primaryButton: { alignItems: "center", justifyContent: "center", borderRadius: 12, paddingHorizontal: 16, paddingVertical: 12, backgroundColor: "#287A3F" },
  primaryButtonText: { color: "#FFFFFF", fontSize: 13, fontWeight: "800" },
  secondaryButton: { alignItems: "center", justifyContent: "center", borderWidth: 1, borderColor: "#BFD2C3", borderRadius: 12, paddingHorizontal: 16, paddingVertical: 10, backgroundColor: "#FFFFFF" },
  secondaryButtonText: { color: "#355C40", fontSize: 13, fontWeight: "800" },
  deleteButton: { alignItems: "center", justifyContent: "center", borderRadius: 12, paddingHorizontal: 16, paddingVertical: 10, backgroundColor: "#FFF0EE" },
  deleteButtonText: { color: "#A53A32", fontSize: 13, fontWeight: "800" },
  disabled: { opacity: 0.45 },
  errorText: { color: "#A53A32", fontSize: 12, lineHeight: 18 },
  opinionList: { gap: 10 },
  listTitle: { color: "#355C40", fontSize: 15, fontWeight: "800" },
  opinionCard: { borderWidth: 1, borderColor: "#DCE7DE", borderRadius: 14, padding: 14, backgroundColor: "#FFFFFF" },
  opinionReportButton: { paddingHorizontal: 8, paddingVertical: 6 },
  opinionReportText: { color: "#A53A32", fontSize: 11, fontWeight: "800" },
  opinionContent: { gap: 8 },
  opinionHeader: { flexDirection: "row", alignItems: "flex-start", gap: 12 },
  opinionFooter: { flexDirection: "row", alignItems: "center", justifyContent: "space-between", gap: 8 },
  opinionName: { color: "#23442B", fontSize: 15, fontWeight: "800" },
  description: { color: "#394B3D", fontSize: 13, lineHeight: 20 },
  timestamp: { flex: 1, color: "#849087", fontSize: 10, lineHeight: 15 },
});
