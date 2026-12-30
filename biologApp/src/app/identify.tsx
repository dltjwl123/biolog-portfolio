import { ApiError } from "@/api/client";
import { CameraView, useCameraPermissions } from "expo-camera";
import { useFocusEffect, useRouter } from "expo-router";
import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import {
  identifyPlant,
  type IdentificationResponse,
} from "@/api/identifications";
import { saveObservation, type ObservationVisibility } from "@/api/observations";
import type { UnlockedChallengeResponse } from "@/api/challenges";
import {
  getPlantOrganLabel,
  PLANT_ORGAN_OPTIONS,
  type PlantOrgan,
} from "@/domain/plantOrgan";
import { IdentificationComparisonModal } from "@/features/identification/components/IdentificationComparisonModal";
import { AuthenticationGuard } from "@/features/auth/components/AuthenticationGuard";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { ChallengeUnlockModal } from "@/features/challenges/components/ChallengeUnlockModal";
import {
  ObservationLocationPickerModal,
  type UserSelectedObservationLocation,
} from "@/features/observation/components/ObservationLocationPickerModal";
import {
  Gesture,
  GestureDetector,
  GestureHandlerRootView,
} from "react-native-gesture-handler";
import {
  ActivityIndicator,
  Alert,
  AppState,
  Image,
  Linking,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { useSharedValue } from "react-native-reanimated";
import { useSafeAreaInsets } from "react-native-safe-area-context";
import { scheduleOnRN } from "react-native-worklets";

const MAX_PHOTO_COUNT = 5;
const ZOOM_GESTURE_SENSITIVITY = 0.22;
const ZOOM_VISIBLE_THRESHOLD = 0.01;

function clampZoom(value: number): number {
  "worklet";
  return Math.min(1, Math.max(0, value));
}

interface ObservationPhoto {
  id: string;
  uri: string;
  organ: PlantOrgan;
  capturedAt: number;
}

interface PendingSave {
  candidateIndex: number;
  visibility: ObservationVisibility;
}

function IdentifyContent() {
  const cameraRef = useRef<CameraView | null>(null);
  const inputLockRef = useRef<boolean>(false);
  const automaticPermissionRequestRef = useRef<boolean>(false);
  const zoomValue = useSharedValue<number>(0);
  const pinchStartZoom = useSharedValue<number>(0);
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { accessToken } = useAuth();
  const [cameraPermission, requestCameraPermission, getCameraPermission] =
    useCameraPermissions();
  const [photos, setPhotos] = useState<ObservationPhoto[]>([]);
  const [selectedPhotoId, setSelectedPhotoId] = useState<string | null>(null);
  const [previewPhotoId, setPreviewPhotoId] = useState<string | null>(null);
  const [isCapturing, setIsCapturing] = useState<boolean>(false);
  const [isRequestingPermissions, setIsRequestingPermissions] =
    useState<boolean>(false);
  const [isRefreshingPermissions, setIsRefreshingPermissions] =
    useState<boolean>(true);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [isSaving, setIsSaving] = useState<boolean>(false);
  const saveLockRef = useRef<boolean>(false);
  const [cameraZoom, setCameraZoom] = useState<number>(0);
  const [identificationResult, setIdentificationResult] =
    useState<IdentificationResponse | null>(null);
  const [pendingSave, setPendingSave] = useState<PendingSave | null>(null);
  const [unlockedChallenges, setUnlockedChallenges] =
    useState<UnlockedChallengeResponse[]>([]);
  const [savedObservationId, setSavedObservationId] = useState<string | null>(null);

  const openObservationDetail = (observationId: string): void => {
    router.replace({
      pathname: "/observations/[observationId]",
      params: { observationId },
    });
  };

  const updateCameraZoom = useCallback((value: number): void => {
    setCameraZoom(value);
  }, []);

  const pinchGesture = useMemo(
    () =>
      Gesture.Pinch()
        .onStart(() => {
          pinchStartZoom.set(zoomValue.get());
        })
        .onUpdate((event) => {
          const nextZoom = clampZoom(
            pinchStartZoom.get() +
              Math.log2(event.scale) * ZOOM_GESTURE_SENSITIVITY,
          );
          zoomValue.set(nextZoom);
          scheduleOnRN(updateCameraZoom, nextZoom);
        }),
    [pinchStartZoom, updateCameraZoom, zoomValue],
  );

  const lastPhoto = photos.at(-1);
  const selectedPhoto =
    photos.find((photo) => photo.id === selectedPhotoId) ?? lastPhoto;
  const previewPhoto =
    photos.find((photo) => photo.id === previewPhotoId) ?? null;
  const inputLocked = isCapturing || isSubmitting;
  const canSubmit = photos.length > 0 && !inputLocked;
  const needsPermissionSettings = Boolean(
    cameraPermission &&
      !cameraPermission.granted &&
      !cameraPermission.canAskAgain,
  );

  useFocusEffect(
    useCallback((): (() => void) => {
      let isActive = true;
      setIsRefreshingPermissions(true);

      const refreshPermissions = async (): Promise<void> => {
        try {
          await getCameraPermission();
        } finally {
          if (isActive) {
            setIsRefreshingPermissions(false);
          }
        }
      };
      void refreshPermissions();

      return (): void => {
        isActive = false;
      };
    }, [getCameraPermission]),
  );

  useEffect((): (() => void) => {
    const subscription = AppState.addEventListener(
      "change",
      (nextState: string): void => {
        if (nextState === "active") {
          void getCameraPermission();
        }
      },
    );
    return (): void => subscription.remove();
  }, [getCameraPermission]);

  const requestRequiredPermissions = useCallback(async (): Promise<void> => {
    if (
      isRequestingPermissions ||
      !cameraPermission
    ) {
      return;
    }

    if (needsPermissionSettings) {
      try {
        await Linking.openSettings();
      } catch {
        Alert.alert(
          "설정을 열 수 없습니다",
          "기기 설정에서 초록담의 카메라 권한을 허용해 주세요.",
        );
      }
      return;
    }

    setIsRequestingPermissions(true);
    try {
      let nextCameraPermission = cameraPermission;
      if (!nextCameraPermission.granted) {
        nextCameraPermission = await requestCameraPermission();
      }

      const permissionWasBlocked =
        (!nextCameraPermission.granted &&
          !nextCameraPermission.canAskAgain);
      await getCameraPermission();
      if (permissionWasBlocked) {
        Alert.alert(
          "권한 설정이 필요합니다",
          "다시 허용하려면 기기 설정에서 초록담의 카메라 권한을 켜 주세요.",
        );
      }
    } catch (error: unknown) {
      const message =
        error instanceof ApiError
          ? error.message
          : "카메라 권한을 요청하지 못했습니다.";
      Alert.alert("권한 요청 실패", message);
    } finally {
      setIsRequestingPermissions(false);
    }
  }, [
    cameraPermission,
    getCameraPermission,
    isRequestingPermissions,
    needsPermissionSettings,
    requestCameraPermission,
  ]);

  useEffect((): (() => void) | undefined => {
    if (
      isRefreshingPermissions ||
      isRequestingPermissions ||
      automaticPermissionRequestRef.current ||
      !cameraPermission
    ) {
      return;
    }

    const hasUndeterminedPermission =
      !cameraPermission.granted && cameraPermission.status === "undetermined";
    if (!hasUndeterminedPermission) {
      return;
    }

    automaticPermissionRequestRef.current = true;
    const requestTimer: ReturnType<typeof setTimeout> = setTimeout((): void => {
      void requestRequiredPermissions();
    }, 0);
    return (): void => clearTimeout(requestTimer);
  }, [
    cameraPermission,
    isRefreshingPermissions,
    isRequestingPermissions,
    requestRequiredPermissions,
  ]);

  const takePhoto = async (): Promise<void> => {
    if (photos.length >= MAX_PHOTO_COUNT || inputLockRef.current) {
      return;
    }

    inputLockRef.current = true;
    setIsCapturing(true);
    try {
      const picture = await cameraRef.current?.takePictureAsync({
        quality: 1,
        skipProcessing: false,
      });

      if (!picture) {
        throw new Error("사진 파일을 생성하지 못했습니다.");
      }

      const capturedAt = Date.now();

      const newPhoto: ObservationPhoto = {
        id: `${capturedAt}-${photos.length}`,
        uri: picture.uri,
        organ: "auto",
        capturedAt,
      };

      setPhotos((currentPhotos) => [...currentPhotos, newPhoto]);
      setSelectedPhotoId(newPhoto.id);
    } catch (error: unknown) {
      const message =
        error instanceof ApiError ? error.message : "촬영 중 오류가 발생했습니다.";
      Alert.alert("촬영 실패", message);
    } finally {
      inputLockRef.current = false;
      setIsCapturing(false);
    }
  };

  const submitIdentification = async (): Promise<void> => {
    if (!canSubmit || !lastPhoto || !accessToken || inputLockRef.current) {
      return;
    }

    inputLockRef.current = true;
    setIsSubmitting(true);
    try {
      const result = await identifyPlant({
        accessToken,
        photos: photos.map((photo) => ({ uri: photo.uri, organ: photo.organ })),
        capturedAt: lastPhoto.capturedAt,
      });
      setIdentificationResult(result);
    } catch (error: unknown) {
      const message =
        error instanceof ApiError ? error.message : "식물 이름을 찾는 중 오류가 발생했습니다.";
      Alert.alert("식물 이름을 찾지 못했어요", message);
    } finally {
      inputLockRef.current = false;
      setIsSubmitting(false);
    }
  };

  const requestLocationForSave = async (
    selectedCandidateIndex: number,
    visibility: ObservationVisibility,
  ): Promise<void> => {
    setPendingSave({ candidateIndex: selectedCandidateIndex, visibility });
  };

  const saveWithLocation = async (
    location: UserSelectedObservationLocation,
  ): Promise<void> => {
    if (
      !identificationResult ||
      !pendingSave ||
      !identificationResult.candidates[pendingSave.candidateIndex] ||
      !accessToken ||
      isSaving ||
      saveLockRef.current
    ) {
      return;
    }

    saveLockRef.current = true;
    setIsSaving(true);
    try {
      const activityResponse = await saveObservation({
        accessToken,
        identificationId: identificationResult.identificationId,
        saveToken: identificationResult.saveToken,
        selectedCandidateIndex: pendingSave.candidateIndex,
        visibility: pendingSave.visibility,
        location,
      });
      setPendingSave(null);
      setIdentificationResult(null);
      const observationId = activityResponse.result.observationId;
      const newlyUnlocked = activityResponse.challengeUpdates.newlyUnlocked;
      if (newlyUnlocked.length > 0) {
        setSavedObservationId(observationId);
        setUnlockedChallenges(newlyUnlocked);
        return;
      }
      Alert.alert("저장 완료", "관찰 기록을 저장했습니다.", [
        {
          text: "확인",
          onPress: () => openObservationDetail(observationId),
        },
      ]);
    } catch (error: unknown) {
      const message =
        error instanceof ApiError ? error.message : "관찰 기록 저장 중 오류가 발생했습니다.";
      Alert.alert("저장 실패", message);
    } finally {
      saveLockRef.current = false;
      setIsSaving(false);
    }
  };

  const updateOrgan = (organ: PlantOrgan): void => {
    if (inputLocked || inputLockRef.current || !selectedPhoto) {
      return;
    }
    setPhotos((currentPhotos) =>
      currentPhotos.map((photo) =>
        photo.id === selectedPhoto.id ? { ...photo, organ } : photo,
      ),
    );
    setPreviewPhotoId(null);
  };

  const removePhoto = (photoId: string): void => {
    if (inputLocked || inputLockRef.current) {
      return;
    }
    setPhotos((currentPhotos) => {
      const remainingPhotos = currentPhotos.filter((photo) => photo.id !== photoId);
      setSelectedPhotoId(remainingPhotos.at(-1)?.id ?? null);
      return remainingPhotos;
    });
    setPreviewPhotoId(null);
  };

  const openPhotoPreview = (photoId: string): void => {
    if (inputLocked || inputLockRef.current) {
      return;
    }
    setSelectedPhotoId(photoId);
    setPreviewPhotoId(photoId);
  };

  if (
    !cameraPermission ||
    isRefreshingPermissions
  ) {
    return (
      <View style={styles.permissionLoadingScreen}>
        <ActivityIndicator color="#287a3f" size="large" />
      </View>
    );
  }

  if (!cameraPermission.granted) {
    return (
      <View
        style={[
          styles.permissionScreen,
          { paddingTop: insets.top + 24, paddingBottom: insets.bottom + 24 },
        ]}
      >
        <Text style={styles.permissionTitle}>
          카메라 권한이 필요합니다
        </Text>
        <Text style={styles.permissionDescription}>
          현장에서 식물 사진을 촬영하려면 카메라 접근을 허용해 주세요.
        </Text>
        <Text style={styles.permissionStatusText}>
          관찰 위치는 이름 찾기 결과를 확인한 뒤 지도에서 직접 선택합니다.
        </Text>
        <Pressable
          accessibilityRole="button"
          disabled={isRequestingPermissions}
          onPress={() => void requestRequiredPermissions()}
          style={[
            styles.permissionButton,
            isRequestingPermissions ? styles.disabled : null,
          ]}
        >
          <Text style={styles.buttonText}>
            {isRequestingPermissions
              ? "권한 확인 중..."
              : needsPermissionSettings
                ? "설정에서 권한 허용"
                : "권한 허용하기"}
          </Text>
        </Pressable>
      </View>
    );
  }

  return (
    <GestureHandlerRootView style={styles.container}>
      <GestureDetector gesture={pinchGesture}>
        <CameraView
          ref={cameraRef}
          style={StyleSheet.absoluteFill}
          facing="back"
          zoom={cameraZoom}
        />
      </GestureDetector>
      <View style={styles.scrimTop} pointerEvents="none" />

      <View style={[styles.topBar, { paddingTop: insets.top + 8 }]}>
        <Pressable
          accessibilityLabel="촬영 화면 닫기"
          onPress={() => router.back()}
          style={styles.backButton}
        >
          <Text style={styles.backText}>‹</Text>
        </Pressable>
        <View style={styles.statusPill}>
          <Text style={styles.statusText}>사진 {photos.length}/{MAX_PHOTO_COUNT}</Text>
        </View>
      </View>

      {cameraZoom > ZOOM_VISIBLE_THRESHOLD ? (
        <Pressable
          accessibilityLabel="카메라 확대 초기화"
          accessibilityRole="button"
          onPress={() => updateCameraZoom(0)}
          style={[styles.zoomPill, { top: insets.top + 60 }]}
        >
          <Text style={styles.zoomText}>
            확대 {Math.round(cameraZoom * 100)}% · 초기화
          </Text>
        </Pressable>
      ) : null}

      <View style={[styles.bottomControls, { paddingBottom: insets.bottom + 12 }]}>
        {photos.length >= MAX_PHOTO_COUNT ? (
          <View style={styles.warningPill}>
            <Text style={styles.warningText}>
              사진은 최대 5장까지 촬영할 수 있습니다
            </Text>
          </View>
        ) : null}

        {photos.length > 0 ? (
          <ScrollView
            contentContainerStyle={styles.thumbnailRow}
            horizontal
            pointerEvents={inputLocked ? "none" : "auto"}
            showsHorizontalScrollIndicator={false}
            style={inputLocked ? styles.disabled : undefined}
          >
            {photos.map((photo, index) => (
              <View key={photo.id} style={styles.thumbnailWrapper}>
                <Pressable
                  accessibilityState={{ disabled: inputLocked }}
                  disabled={inputLocked}
                  onPress={() => openPhotoPreview(photo.id)}
                >
                  <Image
                    source={{ uri: photo.uri }}
                    style={[
                      styles.thumbnail,
                      selectedPhoto?.id === photo.id && styles.thumbnailSelected,
                    ]}
                  />
                  <View style={styles.thumbnailIndex}>
                    <Text style={styles.thumbnailIndexText}>{index + 1}</Text>
                  </View>
                  <View style={styles.thumbnailTypeOverlay}>
                    <Text style={styles.thumbnailTypeText}>
                      {getPlantOrganLabel(photo.organ, "thumbnailLabel")}
                    </Text>
                  </View>
                </Pressable>
              </View>
            ))}
          </ScrollView>
        ) : (
          <Text style={styles.hintText}>같은 식물을 최대 5장까지 촬영하세요</Text>
        )}

        <View style={styles.actionRow}>
          <View style={styles.actionSide} />
          <Pressable
            accessibilityLabel="사진 촬영"
            disabled={photos.length >= MAX_PHOTO_COUNT || isCapturing || isSubmitting}
            onPress={takePhoto}
            style={({ pressed }) => [
              styles.shutterOuter,
              (pressed ||
                isCapturing ||
                isSubmitting ||
                photos.length >= MAX_PHOTO_COUNT) &&
                styles.disabled,
            ]}
          >
            <View style={styles.shutterInner}>
              {isCapturing ? <ActivityIndicator color="#18351f" /> : null}
            </View>
          </Pressable>
          <View style={styles.actionSide}>
            <Pressable
              disabled={!canSubmit}
              onPress={submitIdentification}
              style={[styles.submitButton, !canSubmit && styles.disabled]}
            >
              {isSubmitting ? (
                <ActivityIndicator color="#ffffff" size="small" />
              ) : (
                <Text style={styles.buttonText}>식물 이름 찾기</Text>
              )}
            </Pressable>
          </View>
        </View>
      </View>

      <Modal
        animationType="fade"
        onRequestClose={() => setPreviewPhotoId(null)}
        statusBarTranslucent
        transparent
        visible={previewPhoto !== null}
      >
        <Pressable
          accessibilityLabel="사진 미리보기 닫기"
          onPress={() => setPreviewPhotoId(null)}
          style={[
            styles.previewBackdrop,
            { paddingTop: insets.top + 24, paddingBottom: insets.bottom + 24 },
          ]}
        >
          <Pressable
            onPress={(event) => event.stopPropagation()}
            style={styles.previewContent}
          >
            {previewPhoto ? (
              <Image
                resizeMode="contain"
                source={{ uri: previewPhoto.uri }}
                style={styles.previewImage}
              />
            ) : null}
            {previewPhoto ? (
              <View style={styles.previewOrganRow}>
                {PLANT_ORGAN_OPTIONS.map((option) => (
                  <Pressable
                    key={option.value}
                    disabled={inputLocked}
                    onPress={() => updateOrgan(option.value)}
                    style={[
                      styles.organChip,
                      previewPhoto.organ === option.value && styles.organChipSelected,
                    ]}
                  >
                    <Text
                      adjustsFontSizeToFit
                      minimumFontScale={0.8}
                      numberOfLines={1}
                      style={[
                        styles.organText,
                        previewPhoto.organ === option.value && styles.organTextSelected,
                      ]}
                    >
                      {option.label}
                    </Text>
                  </Pressable>
                ))}
              </View>
            ) : null}
            <View style={styles.previewActionRow}>
              <Pressable
                accessibilityLabel="사진 미리보기 닫기"
                onPress={() => setPreviewPhotoId(null)}
                style={[styles.previewActionButton, styles.previewCloseButton]}
              >
                <Text style={styles.previewActionText}>닫기</Text>
              </Pressable>
              <Pressable
                accessibilityLabel="이 사진 삭제"
                disabled={inputLocked}
                onPress={() => {
                  if (previewPhoto) {
                    removePhoto(previewPhoto.id);
                  }
                }}
                style={[styles.previewActionButton, styles.previewDeleteButton]}
              >
                <Text style={styles.previewActionText}>삭제</Text>
              </Pressable>
            </View>
          </Pressable>
        </Pressable>
      </Modal>

      {identificationResult !== null && pendingSave === null ? (
        <IdentificationComparisonModal
          key={identificationResult.identificationId}
          result={identificationResult}
          photos={photos}
          isSaving={isSaving}
          onClose={() => setIdentificationResult(null)}
          onSave={requestLocationForSave}
        />
      ) : null}

      <ObservationLocationPickerModal
        isSaving={isSaving}
        onCancel={() => setPendingSave(null)}
        onConfirm={saveWithLocation}
        visible={pendingSave !== null}
      />

      <ChallengeUnlockModal
        challenges={unlockedChallenges}
        onContinue={() => {
          setUnlockedChallenges([]);
          if (savedObservationId) {
            openObservationDetail(savedObservationId);
          }
        }}
        onViewChallenges={() => {
          setUnlockedChallenges([]);
          setSavedObservationId(null);
          router.replace("/challenges");
        }}
      />
    </GestureHandlerRootView>
  );
}

export default function IdentifyScreen() {
  const { isAuthenticated, isLoading } = useAuth();

  if (isLoading) {
    return (
      <View style={styles.authLoading}>
        <ActivityIndicator color="#287a3f" size="large" />
      </View>
    );
  }
  if (!isAuthenticated) {
    return <AuthenticationGuard returnTo="identify" />;
  }
  return <IdentifyContent />;
}

const styles = StyleSheet.create({
  authLoading: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#f4f7f2",
  },
  container: { flex: 1, backgroundColor: "#000000" },
  permissionScreen: {
    flex: 1,
    justifyContent: "center",
    paddingHorizontal: 24,
    gap: 16,
    backgroundColor: "#f4f7f2",
  },
  permissionLoadingScreen: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#f4f7f2",
  },
  permissionTitle: { fontSize: 22, fontWeight: "700", color: "#18351f" },
  permissionDescription: { fontSize: 15, lineHeight: 22, color: "#4b5d50" },
  permissionStatusText: { fontSize: 13, color: "#66736a" },
  permissionButton: { backgroundColor: "#287a3f", borderRadius: 12, padding: 16 },
  buttonText: { color: "#ffffff", fontWeight: "700", textAlign: "center" },
  scrimTop: {
    position: "absolute",
    top: 0,
    right: 0,
    left: 0,
    height: 140,
    backgroundColor: "rgba(0, 0, 0, 0.24)",
  },
  topBar: {
    position: "absolute",
    top: 0,
    right: 0,
    left: 0,
    paddingHorizontal: 16,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "space-between",
  },
  backButton: {
    width: 44,
    height: 44,
    alignItems: "center",
    justifyContent: "center",
  },
  backText: {
    color: "#ffffff",
    fontSize: 40,
    lineHeight: 42,
    fontWeight: "300",
    textShadowColor: "rgba(0, 0, 0, 0.65)",
    textShadowOffset: { width: 0, height: 1 },
    textShadowRadius: 3,
  },
  statusPill: {
    minHeight: 38,
    paddingHorizontal: 14,
    borderRadius: 19,
    flexDirection: "row",
    alignItems: "center",
    gap: 10,
    backgroundColor: "rgba(0, 0, 0, 0.52)",
  },
  statusText: { color: "#ffffff", fontSize: 13, fontWeight: "600" },
  zoomPill: {
    position: "absolute",
    alignSelf: "center",
    borderRadius: 16,
    paddingHorizontal: 12,
    paddingVertical: 7,
    backgroundColor: "rgba(0, 0, 0, 0.58)",
  },
  zoomText: {
    color: "#ffffff",
    fontSize: 12,
    fontWeight: "700",
  },
  bottomControls: {
    position: "absolute",
    right: 0,
    bottom: 0,
    left: 0,
    gap: 10,
    paddingTop: 12,
    backgroundColor: "rgba(0, 0, 0, 0.46)",
  },
  warningPill: {
    alignSelf: "center",
    maxWidth: "92%",
    borderRadius: 16,
    paddingHorizontal: 12,
    paddingVertical: 7,
    backgroundColor: "rgba(140, 48, 0, 0.88)",
  },
  warningText: { color: "#ffffff", fontSize: 12, textAlign: "center" },
  organChip: {
    flex: 1,
    height: 36,
    borderWidth: 1,
    borderColor: "rgba(255,255,255,0.65)",
    borderRadius: 16,
    paddingHorizontal: 3,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "rgba(0,0,0,0.42)",
  },
  organChipSelected: { borderColor: "#287a3f", backgroundColor: "#287a3f" },
  organText: { color: "#ffffff", fontSize: 12 },
  organTextSelected: { color: "#ffffff", fontWeight: "700" },
  thumbnailRow: { minWidth: "100%", justifyContent: "center", gap: 7, paddingHorizontal: 16 },
  thumbnailWrapper: { width: 72, height: 72 },
  thumbnail: { width: 72, height: 72, borderRadius: 10, borderWidth: 2, borderColor: "transparent" },
  thumbnailSelected: { borderColor: "#ffffff" },
  thumbnailIndex: {
    position: "absolute",
    left: 4,
    top: 4,
    width: 17,
    height: 17,
    borderRadius: 9,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "rgba(0,0,0,0.68)",
  },
  thumbnailIndexText: { color: "#ffffff", fontSize: 10, fontWeight: "700" },
  thumbnailTypeOverlay: {
    position: "absolute",
    right: 2,
    bottom: 2,
    left: 2,
    height: 22,
    borderBottomRightRadius: 8,
    borderBottomLeftRadius: 8,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "rgba(40, 122, 63, 0.78)",
  },
  thumbnailTypeText: {
    color: "#ffffff",
    fontSize: 11,
    fontWeight: "700",
    textAlign: "center",
  },
  hintText: { color: "rgba(255,255,255,0.82)", fontSize: 13, textAlign: "center" },
  actionRow: {
    minHeight: 76,
    paddingHorizontal: 18,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
  },
  actionSide: { flex: 1, alignItems: "center" },
  shutterOuter: {
    width: 72,
    height: 72,
    borderRadius: 36,
    borderWidth: 4,
    borderColor: "#ffffff",
    padding: 4,
  },
  shutterInner: {
    flex: 1,
    borderRadius: 30,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "#ffffff",
  },
  submitButton: {
    minWidth: 88,
    borderRadius: 18,
    paddingHorizontal: 14,
    paddingVertical: 10,
    backgroundColor: "#287a3f",
  },
  disabled: { opacity: 0.42 },
  previewBackdrop: {
    flex: 1,
    paddingHorizontal: 20,
    alignItems: "center",
    justifyContent: "center",
    backgroundColor: "rgba(0, 0, 0, 0.82)",
  },
  previewContent: {
    width: "100%",
    height: "90%",
    maxWidth: 560,
    gap: 16,
    alignItems: "stretch",
  },
  previewImage: {
    flex: 1,
    width: "100%",
    borderRadius: 12,
    backgroundColor: "#000000",
  },
  previewOrganRow: {
    width: "100%",
    height: 36,
    flexDirection: "row",
    gap: 6,
  },
  previewActionRow: {
    width: "100%",
    flexDirection: "row",
    gap: 12,
  },
  previewActionButton: {
    flex: 1,
    minHeight: 48,
    borderRadius: 12,
    alignItems: "center",
    justifyContent: "center",
    paddingHorizontal: 20,
    paddingVertical: 13,
  },
  previewCloseButton: {
    backgroundColor: "#5b625d",
  },
  previewDeleteButton: {
    backgroundColor: "#c93434",
  },
  previewActionText: {
    color: "#ffffff",
    fontSize: 15,
    fontWeight: "700",
    textAlign: "center",
  },
});
