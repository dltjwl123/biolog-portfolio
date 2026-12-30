const googleSignInConfig = require("./src/features/auth/googleSignInConfig.json");

/**
 * @param {import("expo/config").ConfigContext} context
 * @returns {import("expo/config").ExpoConfig}
 */
module.exports = ({ config }) => {
  const naverMapClientId = process.env.EXPO_PUBLIC_NAVER_MAP_CLIENT_ID?.trim();
  const allowsCleartextTraffic =
    process.env.ALLOW_CLEARTEXT_TRAFFIC === "true";

  return {
    ...config,
    name: config.name ?? "초록담",
    slug: config.slug ?? "biolog-portfolio",
    ios: {
      ...config.ios,
      usesAppleSignIn: true,
    },
    android: {
      ...config.android,
      ...(process.env.GOOGLE_SERVICES_JSON
        ? { googleServicesFile: process.env.GOOGLE_SERVICES_JSON }
        : {}),
    },
    plugins: [
      ...(config.plugins ?? []),
      "expo-apple-authentication",
      [
        "react-native-nitro-google-signin",
        {
          iosUrlScheme: googleSignInConfig.iosClientId.split(".").reverse().join("."),
        },
      ],
      [
        "expo-build-properties",
        {
          android: {
            extraMavenRepos: [
              "https://repository.map.naver.com/archive/maven",
            ],
            usesCleartextTraffic: allowsCleartextTraffic,
          },
          ios: {
            enableSceneSupport: true,
          },
        },
      ],
      [
        "@mj-studio/react-native-naver-map",
        {
          client_id: naverMapClientId,
        },
      ],
      [
        "@react-native-seoul/naver-login",
        {
          urlScheme: "demoportfolioauth",
        },
      ],
    ],
  };
};
