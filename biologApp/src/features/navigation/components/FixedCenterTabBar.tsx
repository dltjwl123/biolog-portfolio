import { Tabs } from "expo-router";
import { SymbolView } from "expo-symbols";
import { useState, type ComponentProps } from "react";
import { Pressable, StyleSheet, Text, View } from "react-native";

const TAB_BAR_HEIGHT = 72;
const TAB_BAR_PADDING_BOTTOM = 8;
const TAB_ICON_SIZE = 24;
const CAPTURE_SLOT_WIDTH = 84;
const ACTIVE_TINT_COLOR = "#3C9A5F";
const INACTIVE_TINT_COLOR = "#8A968C";

type ExpoTabBarProps = Parameters<
  NonNullable<ComponentProps<typeof Tabs>["tabBar"]>
>[0];

type TabRoute = ExpoTabBarProps["state"]["routes"][number];

interface FixedCenterTabBarProps {
  onAlbumUpload: () => void;
  onCameraCapture: () => void;
  onTabPress?: (routeName: string) => boolean;
  tabBarProps: ExpoTabBarProps;
}

export function FixedCenterTabBar({
  onAlbumUpload,
  onCameraCapture,
  onTabPress,
  tabBarProps,
}: FixedCenterTabBarProps): React.JSX.Element {
  const [isCaptureMenuOpen, setIsCaptureMenuOpen] = useState<boolean>(false);
  const { descriptors, insets, navigation, state } = tabBarProps;
  const captureIndex = state.routes.findIndex(
    (route: TabRoute): boolean => route.name === "capture",
  );
  const splitIndex = captureIndex >= 0
    ? captureIndex
    : Math.ceil(state.routes.length / 2);
  const leftRoutes = state.routes.slice(0, splitIndex);
  const rightRoutes = state.routes.slice(
    captureIndex >= 0 ? captureIndex + 1 : splitIndex,
  );

  const renderNavigationTab = (route: TabRoute): React.JSX.Element => {
    const { options } = descriptors[route.key];
    const isFocused = state.index === state.routes.indexOf(route);
    const color = isFocused
      ? options.tabBarActiveTintColor ?? ACTIVE_TINT_COLOR
      : options.tabBarInactiveTintColor ?? INACTIVE_TINT_COLOR;
    const label = typeof options.tabBarLabel === "string"
      ? options.tabBarLabel
      : options.title ?? route.name;

    const handlePress = (): void => {
      if (onTabPress?.(route.name)) {
        return;
      }
      const event = navigation.emit({
        type: "tabPress",
        target: route.key,
        canPreventDefault: true,
      });
      if (!isFocused && !event.defaultPrevented) {
        navigation.navigate(route.name, route.params);
      }
    };

    const handleLongPress = (): void => {
      navigation.emit({ type: "tabLongPress", target: route.key });
    };

    return (
      <Pressable
        accessibilityLabel={options.tabBarAccessibilityLabel}
        accessibilityRole="tab"
        accessibilityState={isFocused ? { selected: true } : {}}
        key={route.key}
        onLongPress={handleLongPress}
        onPress={handlePress}
        style={({ pressed }) => [
          styles.navigationTab,
          pressed ? styles.navigationTabPressed : null,
        ]}
        testID={options.tabBarButtonTestID}
      >
        {options.tabBarIcon?.({
          focused: isFocused,
          color,
          size: TAB_ICON_SIZE,
        })}
        {options.tabBarShowLabel !== false ? (
          <Text numberOfLines={1} style={[styles.tabLabel, { color }]}>
            {label}
          </Text>
        ) : null}
      </Pressable>
    );
  };

  const selectCaptureAction = (action: () => void): void => {
    setIsCaptureMenuOpen(false);
    action();
  };

  return (
    <View
      style={[
        styles.tabBar,
        {
          height: TAB_BAR_HEIGHT + insets.bottom,
          paddingBottom: TAB_BAR_PADDING_BOTTOM + insets.bottom,
          paddingLeft: insets.left,
          paddingRight: insets.right,
        },
      ]}
    >
      <View style={styles.tabGroup}>{leftRoutes.map(renderNavigationTab)}</View>
      <View style={styles.captureSlot}>
        {isCaptureMenuOpen ? (
          <View accessibilityRole="menu" style={styles.captureMenu}>
            <Pressable
              accessibilityRole="menuitem"
              onPress={() => selectCaptureAction(onCameraCapture)}
              style={({ pressed }) => [
                styles.captureMenuItem,
                pressed ? styles.navigationTabPressed : null,
              ]}
            >
              <SymbolView
                name={{ ios: "camera.fill", android: "photo_camera", web: "photo_camera" }}
                size={20}
                tintColor={ACTIVE_TINT_COLOR}
              />
              <Text style={styles.captureMenuText}>새로운 식물 촬영하기</Text>
            </Pressable>
            <Pressable
              accessibilityRole="menuitem"
              onPress={() => selectCaptureAction(onAlbumUpload)}
              style={({ pressed }) => [
                styles.captureMenuItem,
                pressed ? styles.navigationTabPressed : null,
              ]}
            >
              <SymbolView
                name={{ ios: "photo.on.rectangle", android: "photo_library", web: "photo_library" }}
                size={20}
                tintColor={ACTIVE_TINT_COLOR}
              />
              <Text style={styles.captureMenuText}>앨범에서 사진 선택</Text>
            </Pressable>
          </View>
        ) : null}
        <Pressable
          accessibilityLabel={isCaptureMenuOpen ? "등록 방식 닫기" : "식물 등록"}
          accessibilityState={{ expanded: isCaptureMenuOpen }}
          accessibilityRole="button"
          onPress={() => setIsCaptureMenuOpen((isOpen: boolean): boolean => !isOpen)}
          style={styles.captureTabButton}
        >
          <View style={styles.captureButton}>
            <SymbolView
              name={{
                ios: "camera.fill",
                android: "photo_camera",
                web: "photo_camera",
              }}
              size={30}
              tintColor="#FFFFFF"
            />
          </View>
        </Pressable>
      </View>
      <View style={styles.tabGroup}>{rightRoutes.map(renderNavigationTab)}</View>
    </View>
  );
}

const styles = StyleSheet.create({
  tabBar: {
    position: "relative",
    flexDirection: "row",
    paddingTop: 8,
    borderTopWidth: StyleSheet.hairlineWidth,
    borderTopColor: "#E2E9E2",
    backgroundColor: "#FFFFFF",
  },
  tabGroup: {
    flex: 1,
    flexDirection: "row",
  },
  navigationTab: {
    flex: 1,
    alignItems: "center",
    justifyContent: "center",
    gap: 3,
  },
  navigationTabPressed: {
    opacity: 0.55,
  },
  tabLabel: {
    fontSize: 12,
    fontWeight: "600",
  },
  captureSlot: {
    width: CAPTURE_SLOT_WIDTH,
    position: "relative",
    alignItems: "center",
  },
  captureTabButton: {
    position: "absolute",
    top: -24,
    width: CAPTURE_SLOT_WIDTH,
    height: TAB_BAR_HEIGHT,
    alignItems: "center",
    zIndex: 1,
  },
  captureButton: {
    width: 62,
    height: 62,
    alignItems: "center",
    justifyContent: "center",
    borderWidth: 4,
    borderColor: "#FFFFFF",
    borderRadius: 31,
    backgroundColor: ACTIVE_TINT_COLOR,
    shadowColor: "#173A22",
    shadowOffset: { width: 0, height: 4 },
    shadowOpacity: 0.22,
    shadowRadius: 7,
    elevation: 8,
  },
  captureMenu: {
    position: "absolute",
    bottom: TAB_BAR_HEIGHT - 2,
    width: 338,
    flexDirection: "row",
    gap: 8,
    padding: 8,
    borderWidth: StyleSheet.hairlineWidth,
    borderColor: "#DCE6DD",
    borderRadius: 18,
    backgroundColor: "#FFFFFF",
    shadowColor: "#173A22",
    shadowOffset: { width: 0, height: 5 },
    shadowOpacity: 0.18,
    shadowRadius: 12,
    elevation: 10,
  },
  captureMenuItem: {
    flex: 1,
    minHeight: 52,
    flexDirection: "row",
    alignItems: "center",
    justifyContent: "center",
    gap: 7,
    borderRadius: 12,
    backgroundColor: "#F3F8F3",
  },
  captureMenuText: {
    color: "#245D36",
    fontSize: 12,
    fontWeight: "700",
  },
});
