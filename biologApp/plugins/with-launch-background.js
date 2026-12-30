const {
  withAndroidStyles,
  withDangerousMod,
} = require("@expo/config-plugins");
const fs = require("node:fs");
const path = require("node:path");

const LAUNCH_BACKGROUND_XML = `<?xml version="1.0" encoding="utf-8"?>
<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
  <item android:drawable="@color/splashscreen_background" />
  <item
    android:drawable="@drawable/splashscreen_logo"
    android:gravity="center" />
</layer-list>
`;

function withLaunchBackground(config) {
  config = withAndroidStyles(config, (stylesConfig) => {
    const styles = stylesConfig.modResults.resources.style ?? [];
    const appTheme = styles.find((style) => style.$?.name === "AppTheme");

    if (!appTheme) {
      throw new Error("Android AppTheme was not generated.");
    }

    appTheme.item = (appTheme.item ?? []).filter(
      (item) => item.$?.name !== "android:windowBackground",
    );
    appTheme.item.push({
      $: { name: "android:windowBackground" },
      _: "@drawable/launch_background",
    });

    return stylesConfig;
  });

  return withDangerousMod(config, [
    "android",
    async (androidConfig) => {
      const drawableDirectory = path.join(
        androidConfig.modRequest.platformProjectRoot,
        "app",
        "src",
        "main",
        "res",
        "drawable",
      );
      await fs.promises.mkdir(drawableDirectory, { recursive: true });
      await fs.promises.writeFile(
        path.join(drawableDirectory, "launch_background.xml"),
        LAUNCH_BACKGROUND_XML,
        "utf8",
      );
      return androidConfig;
    },
  ]);
}

module.exports = withLaunchBackground;
