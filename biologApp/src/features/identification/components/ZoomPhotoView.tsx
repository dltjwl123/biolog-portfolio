import { type ReactElement } from "react";
import { Pressable, StyleSheet, Text, View, useWindowDimensions } from "react-native";
import { Gesture, GestureDetector } from "react-native-gesture-handler";
import Animated, { useAnimatedStyle, useSharedValue } from "react-native-reanimated";

import { ComparisonPhoto } from "./ComparisonPhoto";

interface ZoomPhotoViewProps {
  uri: string;
  label: string;
  credit: string | null;
}

function clamp(value: number, minimum: number, maximum: number): number {
  "worklet";
  return Math.max(minimum, Math.min(maximum, value));
}

export function ZoomPhotoView({ uri, label, credit }: ZoomPhotoViewProps): ReactElement {
  const { width, height } = useWindowDimensions();
  const scale = useSharedValue<number>(1);
  const initialScale = useSharedValue<number>(1);
  const offsetX = useSharedValue<number>(0);
  const offsetY = useSharedValue<number>(0);
  const initialX = useSharedValue<number>(0);
  const initialY = useSharedValue<number>(0);

  const reset = (): void => {
    scale.set(1);
    offsetX.set(0);
    offsetY.set(0);
  };
  const changeZoom = (amount: number): void => {
    scale.set(clamp(scale.get() + amount, 1, 5));
    offsetX.set(0);
    offsetY.set(0);
  };
  const pinch = Gesture.Pinch()
    .onStart(() => { initialScale.set(scale.get()); })
    .onUpdate((event) => {
      scale.set(clamp(initialScale.get() * event.scale, 1, 5));
      if (scale.get() === 1) { offsetX.set(0); offsetY.set(0); }
    });
  const pan = Gesture.Pan()
    .onStart(() => { initialX.set(offsetX.get()); initialY.set(offsetY.get()); })
    .onUpdate((event) => {
      const limitX: number = width * (scale.get() - 1) / 2;
      const limitY: number = height * (scale.get() - 1) / 2;
      offsetX.set(clamp(initialX.get() + event.translationX, -limitX, limitX));
      offsetY.set(clamp(initialY.get() + event.translationY, -limitY, limitY));
    });
  const imageStyle = useAnimatedStyle(() => ({
    transform: [{ translateX: offsetX.get() }, { translateY: offsetY.get() }, { scale: scale.get() }],
  }));

  return (
    <View style={styles.container}>
      <GestureDetector gesture={Gesture.Simultaneous(pinch, pan)}>
        <View style={styles.viewport}>
          <Animated.View style={[styles.image, imageStyle]}>
            <ComparisonPhoto key={uri} uri={uri} label={label} />
          </Animated.View>
        </View>
      </GestureDetector>
      {credit ? <Text style={styles.credit}>{credit}</Text> : null}
      <Text style={styles.hint}>두 손가락으로 확대하고, 드래그해서 살펴보세요</Text>
      <View style={styles.controls}>
        <Pressable accessibilityRole="button" accessibilityLabel="사진 축소" onPress={() => changeZoom(-0.5)} style={styles.button}><Text style={styles.buttonText}>−</Text></Pressable>
        <Pressable accessibilityRole="button" onPress={reset} style={styles.button}><Text style={styles.buttonText}>원래 크기</Text></Pressable>
        <Pressable accessibilityRole="button" accessibilityLabel="사진 확대" onPress={() => changeZoom(0.5)} style={styles.button}><Text style={styles.buttonText}>＋</Text></Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flex: 1, gap: 12 },
  viewport: { flex: 1, overflow: "hidden", backgroundColor: "#EDF1EC" },
  image: { flex: 1 },
  credit: { color: "#657368", fontSize: 11, paddingHorizontal: 16, textAlign: "center" },
  hint: { color: "#657368", fontSize: 12, textAlign: "center" },
  controls: { flexDirection: "row", justifyContent: "center", gap: 16, paddingBottom: 16 },
  button: { minHeight: 48, minWidth: 56, paddingHorizontal: 16, justifyContent: "center", alignItems: "center", backgroundColor: "#E5EEE5", borderRadius: 14 },
  buttonText: { color: "#244E31", fontWeight: "700", fontSize: 16 },
});
