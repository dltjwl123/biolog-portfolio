import { NaverMapMarkerOverlay } from "@mj-studio/react-native-naver-map";
import { StyleSheet, Text, View } from "react-native";

import type { ObservationMapPointResponse } from "@/api/observations";

export const OBSERVATION_MARKER_WIDTH = 32;
export const OBSERVATION_MARKER_HEIGHT = 40;
export const SELECTED_OBSERVATION_MARKER_WIDTH = 38;
export const SELECTED_OBSERVATION_MARKER_HEIGHT = 48;

interface ObservationMarkerProps {
  observation: Pick<ObservationMapPointResponse,
    "latitude" | "longitude" | "isMine" | "isObscured">;
  selected?: boolean;
  onTap: () => void;
}

export function ObservationMarker({
  observation,
  selected = false,
  onTap,
}: ObservationMarkerProps): React.JSX.Element {
  const width: number = selected
    ? SELECTED_OBSERVATION_MARKER_WIDTH : OBSERVATION_MARKER_WIDTH;
  const height: number = selected
    ? SELECTED_OBSERVATION_MARKER_HEIGHT : OBSERVATION_MARKER_HEIGHT;
  const pinSize: number = selected ? 24 : 20;
  const outerSize: number = selected ? pinSize + 4 : pinSize;
  const centerY: number = height - outerSize * Math.SQRT2 / 2;
  const color: string = observation.isMine ? "#FB8C00" : "#2E7D32";
  const showObscuredLocation: boolean = observation.isObscured && !observation.isMine;

  return (
    <NaverMapMarkerOverlay
      anchor={{ x: 0.5, y: 1 }}
      height={height}
      latitude={observation.latitude}
      longitude={observation.longitude}
      onTap={onTap}
      width={width}
      zIndex={selected ? 1_000 : 0}
    >
      <View collapsable={false} style={{ width, height }}>
        {selected ? (
          <View style={[styles.pin, {
            width: outerSize,
            height: outerSize,
            left: (width - outerSize) / 2,
            top: centerY - outerSize / 2,
            borderRadius: outerSize / 2,
            borderBottomRightRadius: 0,
          }]} />
        ) : null}
        <View style={[styles.pin, {
          width: pinSize,
          height: pinSize,
          left: (width - pinSize) / 2,
          top: centerY - pinSize / 2,
          borderRadius: pinSize / 2,
          borderBottomRightRadius: 0,
          borderWidth: 2,
          borderColor: color,
        }]} />
        {showObscuredLocation ? (
          <Text
            allowFontScaling={false}
            style={[styles.obscuredLabel, {
              width,
              top: centerY - 10,
              color,
              fontSize: selected ? 17 : 14,
            }]}
          >?</Text>
        ) : null}
      </View>
    </NaverMapMarkerOverlay>
  );
}

const styles = StyleSheet.create({
  pin: {
    position: "absolute",
    backgroundColor: "#FFFFFF",
    transform: [{ rotate: "45deg" }],
  },
  obscuredLabel: {
    position: "absolute",
    textAlign: "center",
    lineHeight: 20,
    fontWeight: "800",
    includeFontPadding: false,
  },
});
