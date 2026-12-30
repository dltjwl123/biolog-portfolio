import { Tabs } from "expo-router";
import { SymbolView } from "expo-symbols";
import { useSafeAreaInsets } from "react-native-safe-area-context";

import { useAuth } from "@/features/auth/contexts/AuthContext";
import {
  type AuthenticationReturnTo,
  useAuthenticationNavigation,
} from "@/features/auth/navigation";
import { FixedCenterTabBar } from "@/features/navigation/components/FixedCenterTabBar";

function TabLayout(): React.JSX.Element {
  const { isAuthenticated } = useAuth();
  const { openProtectedRoute } = useAuthenticationNavigation();
  const insets = useSafeAreaInsets();
  const protectedTabs: Partial<Record<string, AuthenticationReturnTo>> = {
    collection: "collection",
    profile: "profile",
  };

  const handleTabPress = (routeName: string): boolean => {
    const destination = protectedTabs[routeName];
    if (isAuthenticated || !destination) {
      return false;
    }
    openProtectedRoute(destination);
    return true;
  };

  return (
    <Tabs
      tabBar={(props) => (
        <FixedCenterTabBar
          onAlbumUpload={() => openProtectedRoute("album-upload")}
          onCameraCapture={() => openProtectedRoute("identify")}
          onTabPress={handleTabPress}
          tabBarProps={props}
        />
      )}
      screenOptions={{
        headerShown: false,
        sceneStyle: {
          paddingTop: insets.top,
          paddingLeft: insets.left,
          paddingRight: insets.right,
        },
        tabBarActiveTintColor: "#3C9A5F",
        tabBarInactiveTintColor: "#8A968C",
      }}
    >
      <Tabs.Screen
        name="home"
        options={{
          title: "홈",
          tabBarIcon: ({ color, focused, size }) => (
            <SymbolView
              name={{
                ios: focused ? "house.fill" : "house",
                android: "home",
                web: "home",
              }}
              size={size}
              tintColor={color}
            />
          ),
        }}
      />
      <Tabs.Screen
        name="map"
        options={{
          title: "지도",
          tabBarIcon: ({ color, focused, size }) => (
            <SymbolView
              name={{
                ios: focused ? "map.fill" : "map",
                android: "map",
                web: "map",
              }}
              size={size}
              tintColor={color}
            />
          ),
        }}
      />
      <Tabs.Screen
        name="capture"
        options={{
          href: null,
          title: "촬영",
        }}
      />
      <Tabs.Screen
        name="collection"
        options={{
          title: "내 도감",
          tabBarIcon: ({ color, focused, size }) => (
            <SymbolView
              name={{
                ios: focused ? "book.closed.fill" : "book.closed",
                android: "menu_book",
                web: "menu_book",
              }}
              size={size}
              tintColor={color}
            />
          ),
        }}
      />
      <Tabs.Screen
        name="profile"
        options={{
          title: "프로필",
          tabBarIcon: ({ color, focused, size }) => (
            <SymbolView
              name={{
                ios: focused ? "person.crop.circle.fill" : "person.crop.circle",
                android: "account_circle",
                web: "account_circle",
              }}
              size={size}
              tintColor={color}
            />
          ),
        }}
      />
    </Tabs>
  );
}

export default TabLayout;
