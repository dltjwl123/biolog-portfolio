import { ApiError } from "@/api/client";
import * as ImagePicker from "expo-image-picker";
import { useRouter } from "expo-router";
import { useRef, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import type { UnlockedChallengeResponse } from "@/api/challenges";
import {
  identifyPlant,
  type IdentificationResponse,
} from "@/api/identifications";
import { saveObservation, type ObservationVisibility } from "@/api/observations";
import {
  getPlantOrganLabel,
  PLANT_ORGAN_OPTIONS,
  type PlantOrgan,
} from "@/domain/plantOrgan";
import { AuthenticationGuard } from "@/features/auth/components/AuthenticationGuard";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { ChallengeUnlockModal } from "@/features/challenges/components/ChallengeUnlockModal";
import { IdentificationComparisonModal } from "@/features/identification/components/IdentificationComparisonModal";
import {
  ObservationLocationPickerModal,
  type UserSelectedObservationLocation,
} from "@/features/observation/components/ObservationLocationPickerModal";

const MAX_PHOTO_COUNT = 5;
const SUPPORTED_IMAGE_TYPES = new Set<string>(["image/jpeg", "image/png"]);

interface AlbumPhoto {
  id: string;
  uri: string;
  organ: PlantOrgan;
}

interface PendingSave {
  candidateIndex: number;
  visibility: ObservationVisibility;
}

function AlbumUploadContent(): React.JSX.Element {
  const router = useRouter();
  const insets = useSafeAreaInsets();
  const { accessToken } = useAuth();
  const requestLockRef = useRef<boolean>(false);
  const [photos, setPhotos] = useState<AlbumPhoto[]>([]);
  const [isSubmitting, setIsSubmitting] = useState<boolean>(false);
  const [isSaving, setIsSaving] = useState<boolean>(false);
  const [identificationResult, setIdentificationResult] =
    useState<IdentificationResponse | null>(null);
  const [pendingSave, setPendingSave] = useState<PendingSave | null>(null);
  const [unlockedChallenges, setUnlockedChallenges] =
    useState<UnlockedChallengeResponse[]>([]);
  const [savedObservationId, setSavedObservationId] = useState<string | null>(null);

  const selectPhotos = async (): Promise<void> => {
    if (requestLockRef.current || isSubmitting) {
      return;
    }
    try {
      const result: ImagePicker.ImagePickerResult =
        await ImagePicker.launchImageLibraryAsync({
          mediaTypes: ["images"],
          allowsMultipleSelection: true,
          orderedSelection: true,
          selectionLimit: MAX_PHOTO_COUNT,
          exif: false,
          quality: 1,
          preferredAssetRepresentationMode:
            ImagePicker.UIImagePickerPreferredAssetRepresentationMode.Compatible,
        });
      if (result.canceled) {
        return;
      }
      const unsupported: ImagePicker.ImagePickerAsset | undefined = result.assets.find(
        (asset: ImagePicker.ImagePickerAsset): boolean =>
          Boolean(asset.mimeType && !SUPPORTED_IMAGE_TYPES.has(asset.mimeType)),
      );
      if (unsupported) {
        Alert.alert("지원하지 않는 사진", "JPG 또는 PNG 사진만 업로드할 수 있습니다.");
        return;
      }
      const selectionId: number = Date.now();
      const nextPhotos: AlbumPhoto[] = result.assets
        .slice(0, MAX_PHOTO_COUNT)
        .map((asset: ImagePicker.ImagePickerAsset, index: number): AlbumPhoto => ({
          id: `${selectionId}-${asset.assetId ?? index}`,
          uri: asset.uri,
          organ: "auto",
        }));
      setPhotos(nextPhotos);
    } catch (error: unknown) {
      const message: string =
        error instanceof ApiError ? error.message : "앨범에서 사진을 불러오지 못했습니다.";
      Alert.alert("사진 선택 실패", message);
    }
  };

  const updateOrgan = (photoId: string, organ: PlantOrgan): void => {
    if (isSubmitting) {
      return;
    }
    setPhotos((current: AlbumPhoto[]): AlbumPhoto[] =>
      current.map((photo: AlbumPhoto): AlbumPhoto =>
        photo.id === photoId ? { ...photo, organ } : photo,
      ),
    );
  };

  const submitIdentification = async (): Promise<void> => {
    if (!accessToken || photos.length === 0 || requestLockRef.current) {
      return;
    }
    requestLockRef.current = true;
    setIsSubmitting(true);
    try {
      const result: IdentificationResponse = await identifyPlant({
        accessToken,
        photos: photos.map((photo: AlbumPhoto) => ({
          uri: photo.uri,
          organ: photo.organ,
        })),
        capturedAt: Date.now(),
      });
      setIdentificationResult(result);
    } catch (error: unknown) {
      const message: string =
        error instanceof ApiError ? error.message : "식물 이름을 찾는 중 오류가 발생했습니다.";
      Alert.alert("식물 이름을 찾지 못했어요", message);
    } finally {
      requestLockRef.current = false;
      setIsSubmitting(false);
    }
  };

  const requestLocationForSave = async (
    candidateIndex: number,
    visibility: ObservationVisibility,
  ): Promise<void> => {
    setPendingSave({ candidateIndex, visibility });
  };

  const saveWithLocation = async (
    location: UserSelectedObservationLocation,
  ): Promise<void> => {
    if (!identificationResult || !pendingSave || !accessToken || requestLockRef.current) {
      return;
    }
    requestLockRef.current = true;
    setIsSaving(true);
    try {
      const response = await saveObservation({
        accessToken,
        identificationId: identificationResult.identificationId,
        saveToken: identificationResult.saveToken,
        selectedCandidateIndex: pendingSave.candidateIndex,
        visibility: pendingSave.visibility,
        location,
      });
      const observationId: string = response.result.observationId;
      const newlyUnlocked: UnlockedChallengeResponse[] =
        response.challengeUpdates.newlyUnlocked;
      setPendingSave(null);
      setIdentificationResult(null);
      if (newlyUnlocked.length > 0) {
        setSavedObservationId(observationId);
        setUnlockedChallenges(newlyUnlocked);
        return;
      }
      Alert.alert("저장 완료", "관찰 기록을 저장했습니다.", [
        {
          text: "확인",
          onPress: (): void =>
            router.replace({
              pathname: "/observations/[observationId]",
              params: { observationId },
            }),
        },
      ]);
    } catch (error: unknown) {
      const message: string =
        error instanceof ApiError ? error.message : "관찰 기록 저장 중 오류가 발생했습니다.";
      Alert.alert("저장 실패", message);
    } finally {
      requestLockRef.current = false;
      setIsSaving(false);
    }
  };

  return (
    <View
      style={[
        styles.screen,
        {
          paddingTop: insets.top,
          paddingLeft: insets.left,
          paddingRight: insets.right,
        },
      ]}
    >
      <View style={styles.pageHeader}>
        <Pressable onPress={() => router.back()} style={styles.headerButton}>
          <Text style={styles.backText}>‹</Text>
        </Pressable>
        <View style={styles.pageHeading}>
          <Text style={styles.pageTitle}>앨범에서 사진 선택</Text>
          <Text style={styles.pageDescription}>같은 식물의 사진을 1~5장 선택하세요</Text>
        </View>
        <View style={styles.headerButton} />
      </View>

      <ScrollView contentContainerStyle={styles.content}>
        <Pressable
          disabled={isSubmitting}
          onPress={() => void selectPhotos()}
          style={[styles.albumButton, isSubmitting && styles.disabled]}
        >
          <Text style={styles.albumButtonTitle}>
            {photos.length === 0 ? "앨범에서 사진 선택" : "사진 다시 선택"}
          </Text>
          <Text style={styles.albumButtonDescription}>최소 1장 · 최대 5장</Text>
        </Pressable>

        {photos.map((photo: AlbumPhoto, index: number) => (
          <View key={photo.id} style={styles.photoCard}>
            <Image source={{ uri: photo.uri }} style={styles.photoPreview} />
            <View style={styles.photoInfo}>
              <Text style={styles.photoTitle}>사진 {index + 1}</Text>
              <Text style={styles.photoOrgan}>
                {getPlantOrganLabel(photo.organ, "thumbnailLabel")}
              </Text>
              <View style={styles.organOptions}>
                {PLANT_ORGAN_OPTIONS.map((option) => (
                  <Pressable
                    key={option.value}
                    disabled={isSubmitting}
                    onPress={() => updateOrgan(photo.id, option.value)}
                    style={[
                      styles.organChip,
                      photo.organ === option.value && styles.organChipSelected,
                    ]}
                  >
                    <Text
                      style={[
                        styles.organChipText,
                        photo.organ === option.value && styles.organChipTextSelected,
                      ]}
                    >
                      {option.label}
                    </Text>
                  </Pressable>
                ))}
              </View>
            </View>
          </View>
        ))}
      </ScrollView>

      <View style={[styles.footer, { paddingBottom: insets.bottom + 16 }]}>
        <Text style={styles.footerHint}>
          이름 찾기 결과를 확인한 다음 관찰 위치를 직접 정할 수 있습니다
        </Text>
        <Pressable
          disabled={photos.length === 0 || isSubmitting}
          onPress={() => void submitIdentification()}
          style={[
            styles.primaryButton,
            (photos.length === 0 || isSubmitting) && styles.disabled,
          ]}
        >
          {isSubmitting ? (
            <ActivityIndicator color="#FFFFFF" />
          ) : (
            <Text style={styles.primaryButtonText}>식물 이름 찾기</Text>
          )}
        </Pressable>
      </View>

      {identificationResult && pendingSave === null ? (
        <IdentificationComparisonModal
          isSaving={isSaving}
          onClose={() => setIdentificationResult(null)}
          onSave={requestLocationForSave}
          photos={photos}
          result={identificationResult}
          sourceLabel="앨범으로"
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
            router.replace({
              pathname: "/observations/[observationId]",
              params: { observationId: savedObservationId },
            });
          }
        }}
        onViewChallenges={() => {
          setUnlockedChallenges([]);
          setSavedObservationId(null);
          router.replace("/challenges");
        }}
      />
    </View>
  );
}

export default function AlbumUploadScreen(): React.JSX.Element {
  const { isAuthenticated, isLoading } = useAuth();
  if (isLoading) {
    return (
      <View style={styles.loadingScreen}>
        <ActivityIndicator color="#287A3F" size="large" />
      </View>
    );
  }
  if (!isAuthenticated) {
    return <AuthenticationGuard returnTo="album-upload" />;
  }
  return <AlbumUploadContent />;
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: "#F4F7F2" },
  loadingScreen: { flex: 1, alignItems: "center", justifyContent: "center", backgroundColor: "#F4F7F2" },
  pageHeader: { minHeight: 72, flexDirection: "row", alignItems: "center", paddingHorizontal: 12, borderBottomWidth: StyleSheet.hairlineWidth, borderBottomColor: "#DDE6DE", backgroundColor: "#FFFFFF" },
  headerButton: { width: 52, minHeight: 48, alignItems: "center", justifyContent: "center" },
  backText: { color: "#245D36", fontSize: 40, lineHeight: 42, fontWeight: "300" },
  pageHeading: { flex: 1, alignItems: "center", gap: 3 },
  pageTitle: { color: "#18351F", fontSize: 19, fontWeight: "800" },
  pageDescription: { color: "#607064", fontSize: 12 },
  content: { gap: 14, padding: 18, paddingBottom: 130 },
  albumButton: { minHeight: 104, alignItems: "center", justifyContent: "center", gap: 6, borderWidth: 1.5, borderStyle: "dashed", borderColor: "#66A779", borderRadius: 18, backgroundColor: "#FFFFFF" },
  albumButtonTitle: { color: "#287A3F", fontSize: 17, fontWeight: "800" },
  albumButtonDescription: { color: "#738078", fontSize: 13 },
  photoCard: { flexDirection: "row", gap: 14, padding: 12, borderRadius: 16, backgroundColor: "#FFFFFF" },
  photoPreview: { width: 104, height: 104, borderRadius: 12, backgroundColor: "#E7ECE7" },
  photoInfo: { flex: 1, gap: 7 },
  photoTitle: { color: "#18351F", fontSize: 15, fontWeight: "800" },
  photoOrgan: { color: "#4F6254", fontSize: 12 },
  organOptions: { flexDirection: "row", flexWrap: "wrap", gap: 5 },
  organChip: { paddingHorizontal: 9, paddingVertical: 6, borderWidth: 1, borderColor: "#C8D5CA", borderRadius: 14, backgroundColor: "#F7F9F7" },
  organChipSelected: { borderColor: "#287A3F", backgroundColor: "#287A3F" },
  organChipText: { color: "#526158", fontSize: 11, fontWeight: "600" },
  organChipTextSelected: { color: "#FFFFFF" },
  footer: { position: "absolute", right: 0, bottom: 0, left: 0, gap: 9, padding: 16, borderTopWidth: StyleSheet.hairlineWidth, borderTopColor: "#DDE6DE", backgroundColor: "#FFFFFF" },
  footerHint: { color: "#607064", fontSize: 12, textAlign: "center" },
  primaryButton: { minHeight: 50, alignItems: "center", justifyContent: "center", borderRadius: 14, backgroundColor: "#287A3F" },
  primaryButtonText: { color: "#FFFFFF", fontSize: 15, fontWeight: "800" },
  disabled: { opacity: 0.45 },
});
