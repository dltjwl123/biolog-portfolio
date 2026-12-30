import { useLocalSearchParams } from "expo-router";
import { useEffect, useRef, useState } from "react";
import { Alert, Linking, Pressable, StyleSheet, Text, View } from "react-native";

import {
  AuthResponse,
  completeKakaoRegistration,
  completeGoogleRegistration,
  completeNaverRegistration,
  completeAppleRegistration,
  signUp,
} from "@/api/auth";
import { ApiError } from "@/api/client";
import { updateUserProfile } from "@/api/profile";
import {
  getActiveLegalTerms,
  type LegalTermResponse,
} from "@/api/legal";
import { useAuth } from "@/features/auth/contexts/AuthContext";
import { useRegistrationDraft } from "@/features/auth/contexts/RegistrationDraftContext";
import { AuthHeader } from "@/features/auth/components/AuthHeader";
import { AuthKeyboardScreen } from "@/features/auth/components/AuthKeyboardScreen";
import { EmailVerificationFields } from "@/features/auth/components/EmailVerificationFields";
import { FormInput } from "@/features/auth/components/FormInput";
import { PrimaryButton } from "@/features/auth/components/PrimaryButton";
import { ProfileDescriptionField } from "@/features/profile/components/ProfileDescriptionField";
import { ProfilePhotoPicker } from "@/features/profile/components/ProfilePhotoPicker";
import {
  ProfilePhotoSelectionError,
  selectProfilePhoto,
} from "@/features/profile/services/selectProfilePhoto";
import {
  completeAuthentication,
  normalizeAuthenticationReturnTo,
  switchToSignup,
} from "@/features/auth/navigation";
import {
  NICKNAME_MAX_LENGTH,
  NICKNAME_MIN_LENGTH,
  isValidEmail,
  isValidNickname,
  normalizeEmail,
} from "@/features/auth/validation";

export default function CompleteProfileScreen() {
  const parameters = useLocalSearchParams<{ returnTo?: string | string[] }>();
  const returnTo = normalizeAuthenticationReturnTo(parameters.returnTo);
  const { establishSession } = useAuth();
  const {
    email,
    password,
    googleRegistrationToken,
    kakaoRegistrationToken,
    naverRegistrationToken,
    appleRegistrationToken,
    clearRegistrationDraft,
  } = useRegistrationDraft();
  const [nickname, setNickname] = useState("");
  const [description, setDescription] = useState("");
  const [recoveryEmail, setRecoveryEmail] = useState("");
  const [recoveryEmailVerified, setRecoveryEmailVerified] = useState(false);
  const [profilePhotoUri, setProfilePhotoUri] = useState<string | null>(null);
  const [photoError, setPhotoError] = useState("");
  const submissionActiveRef = useRef(false);
  const [error, setError] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [legalTerms, setLegalTerms] = useState<LegalTermResponse[]>([]);
  const [acceptedTermIds, setAcceptedTermIds] = useState<number[]>([]);
  const [termsError, setTermsError] = useState<string>("");
  const [isLoadingTerms, setIsLoadingTerms] = useState<boolean>(true);
  const nicknameIsValid = isValidNickname(nickname);
  const isSocialRegistration = Boolean(
    googleRegistrationToken || kakaoRegistrationToken || naverRegistrationToken || appleRegistrationToken,
  );
  const recoveryEmailError =
    recoveryEmail.length > 0 && !isValidEmail(recoveryEmail)
      ? "올바른 이메일 주소를 입력해주세요."
      : "";
  const nicknameError =
    nickname.length > 0 && !nicknameIsValid
      ? `닉네임은 ${NICKNAME_MIN_LENGTH}~${NICKNAME_MAX_LENGTH}자로 입력해주세요.`
      : "";
  const requiredTermIds: number[] = legalTerms
    .filter((term: LegalTermResponse): boolean => term.required)
    .map((term: LegalTermResponse): number => term.id);
  const hasAcceptedAllRequiredTerms: boolean =
    requiredTermIds.length > 0 &&
    requiredTermIds.every((termId: number): boolean =>
      acceptedTermIds.includes(termId),
    );

  useEffect((): (() => void) => {
    let active = true;
    const loadTerms = async (): Promise<void> => {
      setIsLoadingTerms(true);
      setTermsError("");
      try {
        const terms: LegalTermResponse[] = await getActiveLegalTerms();
        if (active) {
          setLegalTerms(terms);
        }
      } catch (loadError: unknown) {
        if (active) {
          setTermsError(
            loadError instanceof ApiError
              ? loadError.message
              : "약관을 불러오지 못했습니다. 잠시 후 다시 시도해주세요.",
          );
        }
      } finally {
        if (active) {
          setIsLoadingTerms(false);
        }
      }
    };
    void loadTerms();
    return (): void => {
      active = false;
    };
  }, []);

  const toggleTerm = (termId: number): void => {
    setAcceptedTermIds((currentTermIds: number[]): number[] =>
      currentTermIds.includes(termId)
        ? currentTermIds.filter((currentId: number): boolean => currentId !== termId)
        : [...currentTermIds, termId],
    );
    setError("");
  };

  const openTerm = async (publicUrl: string): Promise<void> => {
    try {
      await Linking.openURL(publicUrl);
    } catch {
      Alert.alert("문서를 열 수 없습니다", "잠시 후 다시 시도해주세요.");
    }
  };

  const handleSelectPhoto = async (): Promise<void> => {
    setPhotoError("");
    try {
      const selectedPhotoUri = await selectProfilePhoto();
      if (selectedPhotoUri) {
        setProfilePhotoUri(selectedPhotoUri);
      }
    } catch (selectionError: unknown) {
      setPhotoError(
        selectionError instanceof ProfilePhotoSelectionError
          ? selectionError.message
          : "사진을 불러오지 못했습니다.",
      );
    }
  };

  const handleComplete = async (): Promise<void> => {
    const normalizedNickname = nickname.trim();
    if (!isValidNickname(normalizedNickname)) {
      setError(
        normalizedNickname
          ? `닉네임은 ${NICKNAME_MIN_LENGTH}~${NICKNAME_MAX_LENGTH}자로 입력해주세요.`
          : "닉네임을 입력해주세요.",
      );
      return;
    }
    if (
      isSocialRegistration &&
      (!isValidEmail(recoveryEmail) || !recoveryEmailVerified)
    ) {
      setError("복구 이메일 인증을 완료해주세요.");
      return;
    }
    if (!hasAcceptedAllRequiredTerms) {
      setError("필수 약관을 모두 확인하고 동의해주세요.");
      return;
    }
    if (
      !googleRegistrationToken &&
      !kakaoRegistrationToken &&
      !naverRegistrationToken &&
      !appleRegistrationToken &&
      (!email || !password)
    ) {
      setError("회원가입 정보를 다시 입력해주세요.");
      switchToSignup(returnTo);
      return;
    }
    if (submissionActiveRef.current) {
      return;
    }

    submissionActiveRef.current = true;
    setError("");
    setIsSubmitting(true);
    try {
      let result: AuthResponse;
      if (googleRegistrationToken) {
        result = await completeGoogleRegistration(
          googleRegistrationToken,
          normalizedNickname,
          description,
          normalizeEmail(recoveryEmail),
          acceptedTermIds,
        );
      } else if (kakaoRegistrationToken) {
        result = await completeKakaoRegistration(
          kakaoRegistrationToken,
          normalizedNickname,
          description,
          normalizeEmail(recoveryEmail),
          acceptedTermIds,
        );
      } else if (naverRegistrationToken) {
        result = await completeNaverRegistration(
          naverRegistrationToken,
          normalizedNickname,
          description,
          normalizeEmail(recoveryEmail),
          acceptedTermIds,
        );
      } else if (appleRegistrationToken) {
        result = await completeAppleRegistration(
          appleRegistrationToken,
          normalizedNickname,
          description,
          normalizeEmail(recoveryEmail),
          acceptedTermIds,
        );
      } else {
        result = await signUp(
          email,
          password,
          normalizedNickname,
          description,
          acceptedTermIds,
        );
      }

      let photoUploadFailed = false;
      if (profilePhotoUri) {
        try {
          const updatedProfile = await updateUserProfile(
            result.accessToken,
            description,
            profilePhotoUri,
          );
          result = {
            ...result,
            user: {
              ...result.user,
              description: updatedProfile.description,
              profilePhotoUrl: updatedProfile.profilePhotoUrl,
            },
          };
        } catch {
          photoUploadFailed = true;
        }
      }
      clearRegistrationDraft();
      await establishSession(result);
      completeAuthentication(returnTo);
      if (photoUploadFailed) {
        Alert.alert(
          "가입은 완료됐어요",
          "프로필 사진은 저장하지 못했습니다. 내 정보에서 다시 등록해주세요.",
        );
      }
    } catch (submissionError: unknown) {
      setError(
        submissionError instanceof ApiError
          ? submissionError.message
          : "회원가입에 실패했습니다. 잠시 후 다시 시도해주세요.",
      );
    } finally {
      submissionActiveRef.current = false;
      setIsSubmitting(false);
    }
  };

  return (
    <AuthKeyboardScreen
      footer={
        <PrimaryButton
          disabled={
            isSubmitting ||
            isLoadingTerms ||
            !nicknameIsValid ||
            !hasAcceptedAllRequiredTerms ||
            (isSocialRegistration && !recoveryEmailVerified)
          }
          onPress={handleComplete}
          title={isSubmitting ? "가입 중..." : "가입 완료"}
        />
      }
    >
      <AuthHeader
        subtitle={
          isSocialRegistration
            ? "프로필과 계정 복구용 이메일을 등록해주세요."
            : "서비스에서 사용할\n프로필을 완성해주세요."
        }
        title="프로필 완성"
      />
      <View style={styles.form}>
        <ProfilePhotoPicker
          editable
          error={photoError}
          onPress={handleSelectPhoto}
          source={profilePhotoUri ? { uri: profilePhotoUri } : undefined}
        />
        <View style={styles.fields}>
          <FormInput
            autoCapitalize="none"
            autoCorrect={false}
            error={error || nicknameError}
            label="닉네임"
            maxLength={NICKNAME_MAX_LENGTH}
            onChangeText={(value) => {
              setNickname(value);
              setError("");
            }}
            onSubmitEditing={isSocialRegistration ? undefined : handleComplete}
            placeholder="닉네임을 입력해주세요."
            returnKeyType={isSocialRegistration ? "next" : "done"}
            value={nickname}
          />
          {isSocialRegistration ? (
            <EmailVerificationFields
              email={recoveryEmail}
              emailError={recoveryEmailError}
              label="복구 이메일"
              onEmailChange={(value: string): void => {
                setRecoveryEmail(value);
                setError("");
              }}
              onVerifiedChange={setRecoveryEmailVerified}
              purpose="recovery-email"
            />
          ) : null}
          <ProfileDescriptionField
            onChangeText={setDescription}
            value={description}
          />
          <View style={styles.termsSection}>
            <Text style={styles.termsHeading}>필수 확인</Text>
            {legalTerms.map((term: LegalTermResponse) => {
              const accepted: boolean = acceptedTermIds.includes(term.id);
              return (
                <View key={term.id} style={styles.termRow}>
                  <Pressable
                    accessibilityLabel={`${term.title} ${accepted ? "동의 해제" : "동의"}`}
                    accessibilityRole="checkbox"
                    accessibilityState={{ checked: accepted }}
                    onPress={() => toggleTerm(term.id)}
                    style={[styles.checkbox, accepted && styles.checkboxAccepted]}
                  >
                    <Text style={styles.checkmark}>{accepted ? "✓" : ""}</Text>
                  </Pressable>
                  <Pressable
                    accessibilityRole="link"
                    onPress={() => void openTerm(term.publicUrl)}
                    style={styles.termLink}
                  >
                    <Text style={styles.termTitle}>
                      [필수] {term.title}
                    </Text>
                    <Text style={styles.termVersion}>버전 {term.version} · 내용 보기</Text>
                  </Pressable>
                </View>
              );
            })}
            {isLoadingTerms ? (
              <Text style={styles.termsStatus}>필수 약관을 불러오는 중입니다.</Text>
            ) : null}
            {termsError ? <Text style={styles.termsError}>{termsError}</Text> : null}
          </View>
        </View>
      </View>
    </AuthKeyboardScreen>
  );
}

const styles = StyleSheet.create({
  form: { marginTop: 40 },
  fields: { marginTop: 32 },
  termsSection: {
    gap: 10,
    paddingTop: 8,
  },
  termsHeading: { color: "#18351F", fontSize: 14, fontWeight: "800" },
  termRow: {
    flexDirection: "row",
    alignItems: "flex-start",
    gap: 10,
    padding: 12,
    borderWidth: 1,
    borderColor: "#D6E0D7",
    borderRadius: 12,
    backgroundColor: "#FFFFFF",
  },
  checkbox: {
    width: 22,
    height: 22,
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 1,
    borderColor: "#8EA093",
    borderRadius: 6,
    backgroundColor: "#FFFFFF",
  },
  checkboxAccepted: { borderColor: "#287A3F", backgroundColor: "#287A3F" },
  checkmark: { color: "#FFFFFF", fontSize: 14, fontWeight: "900" },
  termLink: { flex: 1, gap: 3 },
  termTitle: { color: "#263B2B", fontSize: 14, fontWeight: "700" },
  termVersion: { color: "#68766C", fontSize: 12, textDecorationLine: "underline" },
  termsStatus: { color: "#68766C", fontSize: 12 },
  termsError: { color: "#A1372C", fontSize: 12, lineHeight: 18 },
});
