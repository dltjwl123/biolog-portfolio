import { useRef, useState, type ReactElement } from "react";
import {
  ActivityIndicator, Modal, Pressable, ScrollView, StyleSheet,
  Text, View, useWindowDimensions,
} from "react-native";
import { GestureHandlerRootView } from "react-native-gesture-handler";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import type { IdentificationCandidateImage, IdentificationResponse } from "@/api/identifications";
import type { ObservationVisibility } from "@/api/observations";
import { ObservationVisibilitySelector } from "@/features/observation/components/ObservationVisibilitySelector";
import { ComparisonPhoto } from "./ComparisonPhoto";
import { ZoomPhotoView } from "./ZoomPhotoView";

interface SubmittedPhoto { id: string; uri: string }
interface ExpandedPhoto { uri: string; label: string; credit: string | null }
interface IdentificationComparisonModalProps {
  result: IdentificationResponse;
  photos: readonly SubmittedPhoto[];
  isSaving: boolean;
  onClose: () => void;
  onSave: (candidateIndex: number, visibility: ObservationVisibility) => Promise<void>;
  sourceLabel?: string;
}
type ComparisonScreen = "compare" | "list" | "save";

function photoCredit(image: IdentificationCandidateImage | undefined): string | null {
  if (!image) return null;
  return [image.author, "Pl@ntNet", image.license, image.citation]
    .filter((value: string | null): value is string => Boolean(value?.trim()))
    .join(" · ");
}

export function IdentificationComparisonModal({
  result, photos, isSaving, onClose, onSave, sourceLabel = "촬영으로",
}: IdentificationComparisonModalProps): ReactElement {
  const insets = useSafeAreaInsets();
  const { height } = useWindowDimensions();
  const [screen, setScreen] = useState<ComparisonScreen>("compare");
  const [candidateIndex, setCandidateIndex] = useState<number>(0);
  const [photoIndex, setPhotoIndex] = useState<number>(0);
  const [referenceIndex, setReferenceIndex] = useState<number>(0);
  const [expanded, setExpanded] = useState<ExpandedPhoto | null>(null);
  const [visibility, setVisibility] = useState<ObservationVisibility>("public");
  const saveLock = useRef<boolean>(false);
  const referenceScroll = useRef<ScrollView | null>(null);
  const referenceThumbnails = useRef<ScrollView | null>(null);
  const candidate = result.candidates[candidateIndex];
  const referenceImages: IdentificationCandidateImage[] = candidate?.images ?? [];
  const reference: IdentificationCandidateImage | undefined = referenceImages[referenceIndex];
  const submitted: SubmittedPhoto | undefined = photos[photoIndex];
  const imageHeight: number = Math.max(112, Math.min(260, (height - insets.top - insets.bottom - 360) / 2));

  const goBack = (): void => {
    if (isSaving || saveLock.current) return;
    if (expanded) setExpanded(null);
    else if (screen !== "compare") setScreen("compare");
    else onClose();
  };
  const changeCandidate = (index: number): void => {
    if (index < 0 || index >= result.candidates.length || isSaving) return;
    setCandidateIndex(index);
    setReferenceIndex(0);
    setScreen("compare");
    referenceScroll.current?.scrollTo({ y: 0, animated: false });
    referenceThumbnails.current?.scrollTo({ x: 0, animated: false });
  };
  const save = async (): Promise<void> => {
    if (!candidate || isSaving || saveLock.current) return;
    saveLock.current = true;
    try { await onSave(candidateIndex, visibility); }
    finally { saveLock.current = false; }
  };

  return (
    <Modal visible animationType="slide" presentationStyle="fullScreen" onRequestClose={goBack}>
      <GestureHandlerRootView style={styles.root}>
        <View style={[styles.safe, { paddingTop: insets.top, paddingBottom: insets.bottom, paddingLeft: insets.left, paddingRight: insets.right }]}>
          <View style={styles.header}>
            <Pressable accessibilityRole="button" disabled={isSaving} onPress={goBack} style={styles.back}>
              <Text style={styles.backText}>〈 {screen === "compare" && !expanded ? sourceLabel : "비교로"}</Text>
            </Pressable>
            <Text accessibilityRole="header" style={styles.title}>{expanded ? "사진 자세히 보기" : screen === "list" ? "다른 식물" : screen === "save" ? "관찰 기록" : "식물 비교"}</Text>
            <Text style={styles.headerCount}>{result.candidates.length}개 후보</Text>
          </View>

          {expanded ? (
            <ZoomPhotoView key={expanded.uri} uri={expanded.uri} label={expanded.label} credit={expanded.credit} />
          ) : screen === "list" ? (
            <ScrollView contentContainerStyle={styles.list}>
              <Text style={styles.description}>비교할 후보를 골라 주세요. 순서는 AI 추천 점수 순입니다.</Text>
              {result.candidates.map((item, index: number) => (
                <Pressable key={`${item.scientificName}-${index}`} accessibilityRole="button" accessibilityState={{ selected: index === candidateIndex }} onPress={() => changeCandidate(index)} style={[styles.listRow, index === candidateIndex && styles.listRowActive]}>
                  <View style={styles.listImage}>
                    <ComparisonPhoto key={item.images?.[0]?.thumbnailUrl ?? "empty"} uri={item.images?.[0]?.thumbnailUrl} label={`${item.speciesName} 비교 사진`} compact />
                  </View>
                  <View style={styles.flex}>
                    <Text style={styles.eyebrow}>{index + 1}번째 후보{index === candidateIndex ? " · 비교 중" : ""}</Text>
                    <Text style={styles.candidateName}>{item.speciesName}</Text>
                    <Text style={styles.scientificName}>{item.scientificNameWithoutAuthor}</Text>
                    {item.images?.[0] ? <Text numberOfLines={2} style={styles.credit}>{photoCredit(item.images[0])}</Text> : null}
                  </View>
                  <Text style={styles.score}>{Math.round(item.score * 100)}%</Text>
                </Pressable>
              ))}
            </ScrollView>
          ) : screen === "save" ? (
            <>
              <ScrollView contentContainerStyle={styles.saveContent}>
                <View style={styles.saveCandidateCard}>
                  <View style={styles.sectionHeading}>
                    <Text style={styles.eyebrow}>선택한 후보 · {candidate ? candidateIndex + 1 : 0} / {result.candidates.length}</Text>
                    {candidate ? <Text style={styles.score}>AI 추천 점수 {Math.round(candidate.score * 100)}%</Text> : null}
                  </View>
                  <Text style={styles.saveName}>{candidate?.speciesName}</Text>
                  <Text style={styles.scientificName}>{candidate?.scientificNameWithoutAuthor}</Text>
                </View>

                <View style={styles.saveComparisonRow}>
                  <View style={styles.savePhotoCard}>
                    <View style={styles.sectionHeading}>
                      <Text style={styles.sectionTitle}>내가 올린 사진</Text>
                      <Text style={styles.eyebrow}>{submitted ? photoIndex + 1 : 0} / {photos.length}</Text>
                    </View>
                    <View style={styles.savePhotoFrame}>
                      <ComparisonPhoto
                        key={submitted?.uri ?? "empty"}
                        uri={submitted?.uri}
                        label={`올린 사진 ${photoIndex + 1}`}
                        onPress={submitted ? () => setExpanded({ uri: submitted.uri, label: "내가 올린 사진", credit: null }) : undefined}
                      />
                    </View>
                    <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.thumbnailStrip}>
                      {photos.map((photo: SubmittedPhoto, index: number) => (
                        <Pressable key={photo.id} accessibilityRole="button" accessibilityLabel={`올린 사진 ${index + 1} 보기`} accessibilityState={{ selected: photoIndex === index }} onPress={() => setPhotoIndex(index)} style={[styles.thumbnail, index === photoIndex && styles.thumbnailActive]}>
                          <ComparisonPhoto key={photo.uri} uri={photo.uri} label={`올린 사진 ${index + 1}`} compact />
                        </Pressable>
                      ))}
                    </ScrollView>
                  </View>

                  <View style={styles.savePhotoCard}>
                    <View style={styles.sectionHeading}>
                      <Text style={styles.sectionTitle}>선택한 종의 사진</Text>
                      <Text style={styles.eyebrow}>{reference ? referenceIndex + 1 : 0} / {referenceImages.length}</Text>
                    </View>
                    <View style={styles.savePhotoFrame}>
                      <ComparisonPhoto
                        key={reference?.imageUrl ?? "empty"}
                        uri={reference?.imageUrl}
                        label={`${candidate?.speciesName ?? "후보"} 비교 사진 ${referenceIndex + 1}`}
                        onPress={reference ? () => setExpanded({ uri: reference.imageUrl, label: `${candidate?.speciesName} 비교 사진`, credit: photoCredit(reference) }) : undefined}
                      />
                    </View>
                    {referenceImages.length > 0 ? (
                      <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.thumbnailStrip}>
                        {referenceImages.map((image: IdentificationCandidateImage, index: number) => (
                          <Pressable key={`${candidateIndex}-${index}`} accessibilityRole="button" accessibilityLabel={`후보 사진 ${index + 1} 보기`} accessibilityState={{ selected: referenceIndex === index }} onPress={() => setReferenceIndex(index)} style={[styles.thumbnail, index === referenceIndex && styles.thumbnailActive]}>
                            <ComparisonPhoto key={image.thumbnailUrl} uri={image.thumbnailUrl} label={`후보 사진 ${index + 1}`} compact />
                          </Pressable>
                        ))}
                      </ScrollView>
                    ) : null}
                    {reference ? <Text style={styles.credit}>{photoCredit(reference)}</Text> : null}
                  </View>
                </View>

                <Text style={styles.description}>사진과 종 정보를 확인한 뒤 관찰 기록을 저장해 주세요.</Text>
                <View style={styles.visibilityField}>
                  <Text style={styles.candidateName}>공개 설정</Text>
                  <ObservationVisibilitySelector
                    disabled={isSaving}
                    onChange={setVisibility}
                    value={visibility}
                  />
                </View>
              </ScrollView>
              <View style={styles.footer}>
                <Pressable accessibilityRole="button" disabled={isSaving} onPress={goBack} style={[styles.secondaryButton, styles.flex]}><Text style={styles.secondaryText}>다시 비교</Text></Pressable>
                <Pressable accessibilityRole="button" accessibilityLabel="관찰 저장" disabled={isSaving || !candidate} onPress={() => { void save(); }} style={[styles.primaryButton, styles.flex, isSaving && styles.disabled]}>
                  {isSaving ? <ActivityIndicator color="#FFFFFF" /> : <Text style={styles.primaryText}>저장</Text>}
                </Pressable>
              </View>
            </>
          ) : (
            <>
              <View style={styles.submittedPanel}>
                <View style={styles.sectionHeading}><Text style={styles.sectionTitle}>내가 올린 사진</Text><Text style={styles.eyebrow}>{photos.length ? photoIndex + 1 : 0} / {photos.length}</Text></View>
                <View style={[styles.photoFrame, { height: imageHeight }]}>
                  <ComparisonPhoto key={submitted?.uri ?? "empty"} uri={submitted?.uri} label={`올린 사진 ${photoIndex + 1}`} onPress={submitted ? () => setExpanded({ uri: submitted.uri, label: "내가 올린 사진", credit: null }) : undefined} />
                  {submitted ? <Pressable accessibilityRole="button" accessibilityLabel="올린 사진 확대" style={styles.expandButton} onPress={() => setExpanded({ uri: submitted.uri, label: "내가 올린 사진", credit: null })}><Text style={styles.expandText}>확대 ↗</Text></Pressable> : null}
                </View>
                <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.thumbnailStrip}>
                  {photos.map((photo: SubmittedPhoto, index: number) => (
                    <Pressable key={photo.id} accessibilityRole="button" accessibilityLabel={`올린 사진 ${index + 1} 보기`} accessibilityState={{ selected: photoIndex === index }} onPress={() => setPhotoIndex(index)} style={[styles.thumbnail, index === photoIndex && styles.thumbnailActive]}>
                      <ComparisonPhoto key={photo.uri} uri={photo.uri} label={`올린 사진 ${index + 1}`} compact />
                    </Pressable>
                  ))}
                </ScrollView>
              </View>

              <ScrollView ref={referenceScroll} style={styles.referencePanel} contentContainerStyle={styles.referenceContent}>
                <View style={styles.candidateHeading}>
                  <Pressable accessibilityRole="button" accessibilityLabel="이전 후보" disabled={candidateIndex === 0} onPress={() => changeCandidate(candidateIndex - 1)} style={[styles.arrow, candidateIndex === 0 && styles.disabled]}><Text style={styles.arrowText}>‹</Text></Pressable>
                  <View style={styles.flex}>
                    <Text style={styles.eyebrow}>비교 중인 후보 · {candidate ? candidateIndex + 1 : 0} / {result.candidates.length}</Text>
                    <Text style={styles.candidateName}>{candidate?.speciesName ?? "찾은 식물이 없어요"}</Text>
                    {candidate ? <Text style={styles.scientificName}>{candidate.scientificNameWithoutAuthor}</Text> : null}
                  </View>
                  <Pressable accessibilityRole="button" accessibilityLabel="다음 후보" disabled={candidateIndex >= result.candidates.length - 1} onPress={() => changeCandidate(candidateIndex + 1)} style={[styles.arrow, candidateIndex >= result.candidates.length - 1 && styles.disabled]}><Text style={styles.arrowText}>›</Text></Pressable>
                </View>
                {candidate ? <View style={styles.sectionHeading}><Text style={styles.score}>AI 추천 점수 {Math.round(candidate.score * 100)}%</Text><Text style={styles.eyebrow}>비교 사진 {reference ? referenceIndex + 1 : 0} / {referenceImages.length}</Text></View> : null}
                <View style={[styles.photoFrame, { height: imageHeight }]}>
                  <ComparisonPhoto key={reference?.imageUrl ?? "empty"} uri={reference?.imageUrl} label={`${candidate?.speciesName ?? "후보"} 비교 사진 ${referenceIndex + 1}`} onPress={reference ? () => setExpanded({ uri: reference.imageUrl, label: `${candidate?.speciesName} 비교 사진`, credit: photoCredit(reference) }) : undefined} />
                  {reference ? <Pressable accessibilityRole="button" accessibilityLabel="후보 사진 확대" style={styles.expandButton} onPress={() => setExpanded({ uri: reference.imageUrl, label: `${candidate?.speciesName} 비교 사진`, credit: photoCredit(reference) })}><Text style={styles.expandText}>확대 ↗</Text></Pressable> : null}
                </View>
                {referenceImages.length > 0 ? (
                  <ScrollView ref={referenceThumbnails} horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.thumbnailStrip}>
                    {referenceImages.map((image: IdentificationCandidateImage, index: number) => (
                      <Pressable key={`${candidateIndex}-${index}`} accessibilityRole="button" accessibilityLabel={`후보 사진 ${index + 1} 보기`} accessibilityState={{ selected: referenceIndex === index }} onPress={() => setReferenceIndex(index)} style={[styles.thumbnail, referenceIndex === index && styles.thumbnailActive]}>
                        <ComparisonPhoto key={image.thumbnailUrl} uri={image.thumbnailUrl} label={`후보 사진 ${index + 1}`} compact />
                      </Pressable>
                    ))}
                  </ScrollView>
                ) : null}
                {reference ? <Text style={styles.credit}>{photoCredit(reference)}</Text> : null}
                <Text style={styles.description}>점수가 높을수록 AI가 우선 추천하는 후보입니다. 정답을 보장하지 않습니다.</Text>
                {result.remainingRequests != null ? <Text style={styles.eyebrow}>오늘 남은 이름 찾기 {result.remainingRequests}회</Text> : null}
              </ScrollView>
              <View style={styles.footer}>
                <Pressable accessibilityRole="button" onPress={() => setScreen("list")} style={[styles.secondaryButton, styles.flex]}><Text style={styles.secondaryText}>다른 식물도 보기</Text></Pressable>
                <Pressable accessibilityRole="button" disabled={!candidate} onPress={() => setScreen("save")} style={[styles.primaryButton, styles.flex, !candidate && styles.disabled]}><Text style={styles.primaryText}>이 식물로 저장하기</Text></Pressable>
              </View>
            </>
          )}
        </View>
      </GestureHandlerRootView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, backgroundColor: "#F8FAF6" },
  safe: { flex: 1, width: "100%", maxWidth: 760, alignSelf: "center" },
  flex: { flex: 1 },
  header: { flexDirection: "row", alignItems: "center", paddingHorizontal: 12, minHeight: 56, gap: 8, borderBottomWidth: 1, borderBottomColor: "#E2E9DF" },
  back: { minHeight: 48, justifyContent: "center", paddingRight: 8 },
  backText: { color: "#36543B", fontWeight: "600", fontSize: 13 },
  title: { flex: 1, color: "#203B28", fontWeight: "800", fontSize: 18 },
  headerCount: { color: "#718077", fontSize: 11 },
  submittedPanel: { paddingHorizontal: 16, paddingTop: 12, paddingBottom: 8, borderBottomWidth: 1, borderBottomColor: "#DDE6D9", backgroundColor: "#FFFFFF" },
  sectionHeading: { flexDirection: "row", alignItems: "center", justifyContent: "space-between", gap: 8, marginBottom: 8, flexWrap: "wrap" },
  sectionTitle: { color: "#344D3B", fontSize: 13, fontWeight: "700" },
  eyebrow: { color: "#718077", fontSize: 11, lineHeight: 16 },
  photoFrame: { borderRadius: 14, overflow: "hidden", backgroundColor: "#EDF1EC" },
  expandButton: { position: "absolute", right: 8, bottom: 8, minHeight: 44, paddingHorizontal: 12, justifyContent: "center", borderRadius: 12, backgroundColor: "rgba(255,255,255,0.93)" },
  expandText: { color: "#244E31", fontSize: 12, fontWeight: "700" },
  thumbnailStrip: { gap: 8, paddingTop: 8, paddingBottom: 2 },
  thumbnail: { width: 46, height: 46, padding: 2, borderWidth: 2, borderColor: "transparent", borderRadius: 9, overflow: "hidden" },
  thumbnailActive: { borderColor: "#287A3F", backgroundColor: "#DCECDC" },
  referencePanel: { flex: 1 },
  referenceContent: { paddingHorizontal: 16, paddingTop: 10, paddingBottom: 16, gap: 8 },
  candidateHeading: { flexDirection: "row", alignItems: "center", gap: 10 },
  arrow: { width: 44, height: 48, alignItems: "center", justifyContent: "center", borderRadius: 12, borderWidth: 1, borderColor: "#DCE5D8", backgroundColor: "#FFFFFF" },
  arrowText: { color: "#287A3F", fontSize: 30 },
  candidateName: { color: "#203B28", fontSize: 16, fontWeight: "700" },
  scientificName: { color: "#718077", fontSize: 12, fontStyle: "italic", marginTop: 2 },
  score: { color: "#287A3F", fontSize: 12, fontWeight: "700" },
  credit: { color: "#718077", fontSize: 10, lineHeight: 15, marginTop: 4 },
  description: { color: "#718077", fontSize: 12, lineHeight: 19 },
  footer: { flexDirection: "row", paddingHorizontal: 16, paddingVertical: 12, gap: 10, borderTopWidth: 1, borderTopColor: "#E2E9DF", backgroundColor: "#FFFFFF" },
  primaryButton: { minHeight: 50, padding: 10, alignItems: "center", justifyContent: "center", backgroundColor: "#287A3F", borderRadius: 14 },
  primaryText: { color: "#FFFFFF", fontSize: 14, fontWeight: "700", textAlign: "center" },
  secondaryButton: { minHeight: 50, padding: 10, alignItems: "center", justifyContent: "center", borderWidth: 1, borderColor: "#CFDDCB", borderRadius: 14 },
  secondaryText: { color: "#36543B", fontSize: 14, fontWeight: "700", textAlign: "center" },
  disabled: { opacity: 0.35 },
  list: { padding: 16, gap: 12 },
  listRow: { flexDirection: "row", alignItems: "center", gap: 12, padding: 12, borderWidth: 1, borderColor: "#E0E7DC", borderRadius: 16, backgroundColor: "#FFFFFF" },
  listRowActive: { borderColor: "#287A3F", backgroundColor: "#EFF6EB" },
  listImage: { width: 64, height: 76, borderRadius: 10, overflow: "hidden" },
  saveContent: { padding: 16, gap: 14 },
  saveCandidateCard: { padding: 16, borderWidth: 1, borderColor: "#DCE5D8", borderRadius: 16, backgroundColor: "#FFFFFF" },
  saveComparisonRow: { flexDirection: "row", gap: 10 },
  savePhotoCard: { flex: 1, minWidth: 0, padding: 10, borderWidth: 1, borderColor: "#DCE5D8", borderRadius: 14, backgroundColor: "#FFFFFF" },
  savePhotoFrame: { height: 160, overflow: "hidden", borderRadius: 12, backgroundColor: "#EDF1EC" },
  saveName: { color: "#203B28", fontSize: 26, fontWeight: "800" },
  visibilityField: { gap: 10, padding: 16, backgroundColor: "#FFFFFF", borderWidth: 1, borderColor: "#DCE5D8", borderRadius: 16, marginTop: 12 },
});
