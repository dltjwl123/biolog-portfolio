import * as Updates from "expo-updates";
import { useEffect, useRef } from "react";
import { Alert } from "react-native";

export function AppUpdateManager(): null {
  const { isUpdatePending } = Updates.useUpdates();
  const hasShownRestartPrompt = useRef<boolean>(false);

  useEffect((): void => {
    if (!isUpdatePending || hasShownRestartPrompt.current) {
      return;
    }

    hasShownRestartPrompt.current = true;
    Alert.alert(
      "업데이트 준비 완료",
      "새 업데이트를 모두 다운로드했습니다. 지금 앱을 재시작해 적용할까요?",
      [
        { text: "나중에", style: "cancel" },
        {
          text: "지금 재시작",
          onPress: (): void => {
            void Updates.reloadAsync().catch((): void => {
              Alert.alert(
                "업데이트 적용 실패",
                "앱을 완전히 종료한 뒤 다시 실행해 주세요.",
              );
            });
          },
        },
      ],
      { cancelable: false },
    );
  }, [isUpdatePending]);

  return null;
}
