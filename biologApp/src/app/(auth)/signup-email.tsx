import { useLocalSearchParams } from "expo-router";
import { useCallback, useEffect, useState } from "react";
import { Keyboard, StyleSheet, View } from "react-native";

import { AuthHeader } from "@/features/auth/components/AuthHeader";
import { AuthKeyboardScreen } from "@/features/auth/components/AuthKeyboardScreen";
import { EmailVerificationFields } from "@/features/auth/components/EmailVerificationFields";
import { FormInput } from "@/features/auth/components/FormInput";
import { PrimaryButton } from "@/features/auth/components/PrimaryButton";
import { useRegistrationDraft } from "@/features/auth/contexts/RegistrationDraftContext";
import {
  continueProfileCompletion,
  normalizeAuthenticationReturnTo,
} from "@/features/auth/navigation";
import {
  PASSWORD_MAX_LENGTH,
  PASSWORD_MIN_LENGTH,
  isValidEmail,
  isValidPassword,
  normalizeEmail,
} from "@/features/auth/validation";

export default function SignupEmailScreen() {
  const parameters = useLocalSearchParams<{ returnTo?: string | string[] }>();
  const returnTo = normalizeAuthenticationReturnTo(parameters.returnTo);
  const { setEmailCredentials } = useRegistrationDraft();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [passwordConfirm, setPasswordConfirm] = useState("");
  const [emailVerified, setEmailVerified] = useState(false);
  const [keyboardVisible, setKeyboardVisible] = useState(false);
  const [touched, setTouched] = useState({
    email: false,
    password: false,
    passwordConfirm: false,
  });

  const emailError =
    touched.email && !email.trim()
      ? "이메일을 입력해주세요."
      : touched.email && !isValidEmail(email)
        ? "올바른 이메일 주소를 입력해주세요."
        : "";
  const passwordError =
    touched.password && !isValidPassword(password)
      ? `비밀번호는 ${PASSWORD_MIN_LENGTH}~${PASSWORD_MAX_LENGTH}자로 입력해주세요.`
      : "";
  const passwordConfirmError =
    touched.passwordConfirm && !passwordConfirm
      ? "비밀번호를 다시 입력해주세요."
      : touched.passwordConfirm && password !== passwordConfirm
        ? "비밀번호가 일치하지 않습니다."
        : "";
  const isFormValid =
    isValidEmail(email) &&
    emailVerified &&
    isValidPassword(password) &&
    password === passwordConfirm;

  const handleVerifiedChange = useCallback((verified: boolean): void => {
    setEmailVerified(verified);
  }, []);

  useEffect(() => {
    const showSubscription = Keyboard.addListener("keyboardDidShow", () => {
      setKeyboardVisible(true);
    });
    const hideSubscription = Keyboard.addListener("keyboardDidHide", () => {
      setKeyboardVisible(false);
    });

    return (): void => {
      showSubscription.remove();
      hideSubscription.remove();
    };
  }, []);

  const handleNext = (): void => {
    if (!isFormValid) {
      return;
    }
    setEmailCredentials(normalizeEmail(email), password);
    continueProfileCompletion(returnTo);
  };

  return (
    <AuthKeyboardScreen
      footer={
        keyboardVisible ? undefined : (
          <PrimaryButton disabled={!isFormValid} onPress={handleNext} title="다음" />
        )
      }
    >
      <AuthHeader
        subtitle="이메일과 비밀번호를 입력해주세요."
        title="이메일 회원가입"
      />
      <View style={styles.form}>
        <EmailVerificationFields
          email={email}
          emailError={emailError}
          onEmailChange={(value) => {
            setEmail(value);
            setTouched((current) => ({ ...current, email: true }));
          }}
          onVerifiedChange={handleVerifiedChange}
        />
        <FormInput
          error={passwordError}
          label="비밀번호"
          maxLength={PASSWORD_MAX_LENGTH}
          onChangeText={(value) => {
            setPassword(value);
            setTouched((current) => ({ ...current, password: true }));
          }}
          placeholder={`${PASSWORD_MIN_LENGTH}~${PASSWORD_MAX_LENGTH}자 비밀번호`}
          secureTextEntry
          value={password}
        />
        <FormInput
          error={passwordConfirmError}
          label="비밀번호 확인"
          maxLength={PASSWORD_MAX_LENGTH}
          onChangeText={(value) => {
            setPasswordConfirm(value);
            setTouched((current) => ({ ...current, passwordConfirm: true }));
          }}
          onSubmitEditing={handleNext}
          placeholder="비밀번호를 다시 입력해주세요."
          returnKeyType="done"
          secureTextEntry
          value={passwordConfirm}
        />
      </View>
    </AuthKeyboardScreen>
  );
}

const styles = StyleSheet.create({
  form: { marginTop: 40 },
});
