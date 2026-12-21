module.exports = ({ config }) => {
  return {
    ...config,
    name: "Afree Auto",
    slug: "afree-auto",
    version: "1.0.0",
    android: {
      ...(config.android || {}),
      package: "com.afreeauto.bot",
      versionCode: 1,
      permissions: [
        "android.permission.SYSTEM_ALERT_WINDOW",
        "android.permission.FOREGROUND_SERVICE"
      ]
    },
    plugins: [
      "./plugins/withAfreeBot"
    ]
  };
};
