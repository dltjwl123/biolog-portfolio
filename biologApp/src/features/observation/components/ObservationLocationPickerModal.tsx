import {
  NaverMapView,
  type Camera,
  type NaverMapViewRef,
} from "@mj-studio/react-native-naver-map";
import * as Location from "expo-location";
import { useEffect, useRef, useState } from "react";
import {
  ActivityIndicator,
  Alert,
  Modal,
  Pressable,
  StyleSheet,
  Text,
  View,
} from "react-native";
import { useSafeAreaInsets } from "react-native-safe-area-context";

const DEFAULT_CAMERA: Camera = {
  latitude: 37.5665,
  longitude: 126.978,
  zoom: 14,
};

export interface UserSelectedObservationLocation {
  latitude: number;
  longitude: number;
}

interface ObservationLocationPickerModalProps {
  isSaving: boolean;
  onCancel: () => void;
  onConfirm: (location: UserSelectedObservationLocation) => Promise<void>;
  visible: boolean;
}

export function ObservationLocationPickerModal({
  isSaving,
  onCancel,
  onConfirm,
  visible,
}: ObservationLocationPickerModalProps): React.JSX.Element {
  const insets = useSafeAreaInsets();
  const [mapCamera, setMapCamera] = useState<Camera>(DEFAULT_CAMERA);
  const [selectedLocation, setSelectedLocation] =
    useState<UserSelectedObservationLocation | null>(null);
  const [isFindingLocation, setIsFindingLocation] = useState<boolean>(false);
  const mapRef = useRef<NaverMapViewRef>(null);
  const hasLocationPermissionRef = useRef<boolean>(false);
  const hasUserMovedCameraRef = useRef<boolean>(false);
  const hasPendingUserCameraChangeRef = useRef<boolean>(false);
  const locationRequestVersionRef = useRef<number>(0);

  useEffect(() => (): void => {
    locationRequestVersionRef.current += 1;
  }, [visible]);

  const initializePicker = (): void => {
    const requestVersion: number = ++locationRequestVersionRef.current;
    const isActive = (): boolean =>
      requestVersion === locationRequestVersionRef.current;
    setMapCamera(DEFAULT_CAMERA);
    setSelectedLocation(null);
    setIsFindingLocation(true);
    hasLocationPermissionRef.current = false;
    hasUserMovedCameraRef.current = false;
    hasPendingUserCameraChangeRef.current = false;

    const initializeLocation = async (): Promise<void> => {
      try {
        const permission: Location.LocationPermissionResponse =
          await Location.requestForegroundPermissionsAsync();
        if (!isActive()) {
          return;
        }
        if (!permission.granted) {
          Alert.alert(
            "위치 권한 없이 계속할 수 있어요",
            "지도를 직접 움직여 가운데 핀을 관찰한 장소에 맞춰 주세요.",
          );
          return;
        }
        hasLocationPermissionRef.current = true;
        mapRef.current?.setLocationTrackingMode("NoFollow");
        const current: Location.LocationObject =
          await Location.getCurrentPositionAsync({
            accuracy: Location.Accuracy.Balanced,
            mayShowUserSettingsDialog: true,
          });
        if (!isActive() || hasUserMovedCameraRef.current) {
          return;
        }
        setMapCamera({
          latitude: current.coords.latitude,
          longitude: current.coords.longitude,
          zoom: 16,
        });
        setSelectedLocation({
          latitude: current.coords.latitude,
          longitude: current.coords.longitude,
        });
      } catch {
        if (!isActive() || hasUserMovedCameraRef.current) {
          return;
        }
        Alert.alert("위치 확인 실패", "현재 위치를 확인하지 못했어요. 지도를 움직여 관찰한 장소를 선택해주세요.");
      } finally {
        if (isActive()) {
          setIsFindingLocation(false);
        }
      }
    };
    void initializeLocation();
  };

  const selectCameraCenter = (camera: Camera): void => {
    if (isSaving || !hasPendingUserCameraChangeRef.current) {
      return;
    }
    hasPendingUserCameraChangeRef.current = false;
    const nextLocation: UserSelectedObservationLocation = {
      latitude: camera.latitude,
      longitude: camera.longitude,
    };
    setSelectedLocation(nextLocation);
  };

  return (
    <Modal
      animationType="slide"
      onRequestClose={onCancel}
      onShow={initializePicker}
      presentationStyle="fullScreen"
      visible={visible}
    >
      <View
        style={[
          styles.screen,
          {
            paddingTop: insets.top,
            paddingBottom: insets.bottom,
            paddingLeft: insets.left,
            paddingRight: insets.right,
          },
        ]}
      >
        <View style={styles.header}>
          <Pressable disabled={isSaving} onPress={onCancel} style={styles.headerButton}>
            <Text style={styles.headerButtonText}>취소</Text>
          </Pressable>
          <View style={styles.heading}>
            <Text style={styles.title}>관찰 위치 정하기</Text>
            <Text style={styles.description}>
              지도를 움직여 가운데 핀을 실제 관찰 장소에 맞추세요
            </Text>
          </View>
          <View style={styles.headerButton} />
        </View>

        <View style={styles.mapContainer}>
          <NaverMapView
            ref={mapRef}
            camera={mapCamera}
            isShowLocationButton
            onInitialized={(): void => {
              if (hasLocationPermissionRef.current) {
                mapRef.current?.setLocationTrackingMode("NoFollow");
              }
            }}
            onCameraChanged={({ reason }): void => {
              if (reason !== "Developer") {
                hasUserMovedCameraRef.current = true;
                hasPendingUserCameraChangeRef.current = true;
              }
            }}
            onCameraIdle={selectCameraCenter}
            style={styles.map}
          />
          <View pointerEvents="none" style={styles.centerPinContainer}>
            <View style={styles.centerPinHead}>
              <View style={styles.centerPinDot} />
            </View>
            <View style={styles.centerPinTip} />
          </View>
          <View pointerEvents="none" style={styles.coordinatePill}>
            <Text style={styles.coordinateText}>
              {selectedLocation
                ? `${selectedLocation.latitude.toFixed(5)}, ${selectedLocation.longitude.toFixed(5)}`
                : isFindingLocation
                  ? "현재 위치를 확인하고 있어요"
                  : "지도를 움직여 저장할 관찰 장소를 선택하세요"}
            </Text>
          </View>
        </View>

        <View style={styles.actions}>
          <Text style={styles.locationNotice}>
            가운데 핀의 위치가 저장됩니다. 현재 위치로 돌아가려면 지도 안의
            위치 버튼을 눌러 주세요.
          </Text>
          <Pressable
            disabled={isSaving || selectedLocation === null}
            onPress={() => {
              if (selectedLocation) {
                void onConfirm(selectedLocation);
              }
            }}
            style={[
              styles.primaryButton,
              (isSaving || selectedLocation === null) && styles.disabled,
            ]}
          >
            {isSaving ? (
              <ActivityIndicator color="#FFFFFF" />
            ) : (
              <Text style={styles.primaryButtonText}>이 장소로 관찰 저장</Text>
            )}
          </Pressable>
        </View>
      </View>
    </Modal>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1, backgroundColor: "#FFFFFF" },
  header: {
    minHeight: 76,
    flexDirection: "row",
    alignItems: "center",
    borderBottomWidth: StyleSheet.hairlineWidth,
    borderBottomColor: "#DDE6DE",
  },
  headerButton: {
    width: 64,
    minHeight: 48,
    alignItems: "center",
    justifyContent: "center",
  },
  headerButtonText: { color: "#287A3F", fontSize: 15, fontWeight: "700" },
  heading: { flex: 1, alignItems: "center", gap: 3 },
  title: { color: "#18351F", fontSize: 18, fontWeight: "800" },
  description: { color: "#607064", fontSize: 11, textAlign: "center" },
  mapContainer: { flex: 1 },
  map: { flex: 1 },
  centerPinContainer: {
    position: "absolute",
    top: "50%",
    left: "50%",
    width: 34,
    height: 44,
    alignItems: "center",
    transform: [{ translateX: -17 }, { translateY: -42 }],
  },
  centerPinHead: {
    zIndex: 1,
    width: 32,
    height: 32,
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 3,
    borderColor: "#FFFFFF",
    borderRadius: 16,
    backgroundColor: "#287A3F",
    shadowColor: "#000000",
    shadowOffset: { width: 0, height: 2 },
    shadowOpacity: 0.24,
    shadowRadius: 3,
    elevation: 4,
  },
  centerPinDot: {
    width: 9,
    height: 9,
    borderRadius: 5,
    backgroundColor: "#FFFFFF",
  },
  centerPinTip: {
    width: 14,
    height: 14,
    marginTop: -8,
    borderRightWidth: 3,
    borderBottomWidth: 3,
    borderColor: "#FFFFFF",
    backgroundColor: "#287A3F",
    transform: [{ rotate: "45deg" }],
  },
  coordinatePill: {
    position: "absolute",
    top: 14,
    alignSelf: "center",
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 16,
    backgroundColor: "rgba(255,255,255,0.92)",
  },
  coordinateText: { color: "#34483A", fontSize: 12, fontWeight: "700" },
  actions: {
    gap: 10,
    padding: 16,
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: "#DDE6DE",
  },
  primaryButton: {
    minHeight: 50,
    alignItems: "center",
    justifyContent: "center",
    borderRadius: 14,
    backgroundColor: "#287A3F",
  },
  primaryButtonText: { color: "#FFFFFF", fontSize: 15, fontWeight: "800" },
  locationNotice: {
    color: "#607064",
    fontSize: 12,
    lineHeight: 18,
    textAlign: "center",
  },
  disabled: { opacity: 0.45 },
});
