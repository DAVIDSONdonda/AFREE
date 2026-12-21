const {
  withAndroidManifest,
  withMainApplication,
  withDangerousMod,
} = require('@expo/config-plugins');
const fs = require('fs');
const path = require('path');

const ANDROID_FILES_DIR = path.join(__dirname, 'android-files');
const PACKAGE_NAME = 'com.afreeauto.bot';
const PACKAGE_PATH = PACKAGE_NAME.replace(/\./g, '/');

function withAfreeBotManifest(config) {
  return withAndroidManifest(config, (cfg) => {
    const manifest = cfg.modResults;
    const app = manifest.manifest.application[0];
    if (!app.service) app.service = [];

    const serviceName = `${PACKAGE_NAME}.AfreeAccessibilityService`;
    const exists = app.service.some((s) => s.$['android:name'] === serviceName);

    if (!exists) {
      app.service.push({
        $: {
          'android:name': serviceName,
          'android:permission': 'android.permission.BIND_ACCESSIBILITY_SERVICE',
          'android:exported': 'true',
          'android:label': 'Afree Auto Bot',
        },
        'intent-filter': [
          {
            action: [
              { $: { 'android:name': 'android.accessibilityservice.AccessibilityService' } },
            ],
          },
        ],
        'meta-data': [
          {
            $: {
              'android:name': 'android.accessibilityservice',
              'android:resource': '@xml/accessibility_service_config',
            },
          },
        ],
      });
    }
    return cfg;
  });
}

function withAfreeBotMainApplication(config) {
  return withMainApplication(config, (cfg) => {
    let contents = cfg.modResults.contents;
    if (!contents.includes('AfreeBotPackage()')) {
      const importLine = `import ${PACKAGE_NAME}.AfreeBotPackage`;
      if (!contents.includes(importLine)) {
        contents = contents.replace(
          /package .+/,
          (match) => `${match}\n${importLine}`
        );
      }
      contents = contents.replace(
        /PackageList\(this\)\.packages\.apply\s*\{/,
        (match) => `${match}\n              add(AfreeBotPackage())`
      );
    }
    cfg.modResults.contents = contents;
    return cfg;
  });
}

function withAfreeBotFiles(config) {
  return withDangerousMod(config, [
    'android',
    async (cfg) => {
      const projectRoot = cfg.modRequest.projectRoot;
      const targetJavaDir = path.join(
        projectRoot,
        'android/app/src/main/java',
        PACKAGE_PATH
      );
      const targetXmlDir = path.join(
        projectRoot,
        'android/app/src/main/res/xml'
      );

      fs.mkdirSync(targetJavaDir, { recursive: true });
      fs.mkdirSync(targetXmlDir, { recursive: true });

      const ktFiles = [
        'AfreeAccessibilityService.kt',
        'AfreeBotModule.kt',
        'AfreeBotPackage.kt',
      ];
      for (const file of ktFiles) {
        fs.copyFileSync(
          path.join(ANDROID_FILES_DIR, file),
          path.join(targetJavaDir, file)
        );
      }

      fs.copyFileSync(
        path.join(ANDROID_FILES_DIR, 'accessibility_service_config.xml'),
        path.join(targetXmlDir, 'accessibility_service_config.xml')
      );

      return cfg;
    },
  ]);
}

module.exports = function withAfreeBot(config) {
  config = withAfreeBotManifest(config);
  config = withAfreeBotMainApplication(config);
  config = withAfreeBotFiles(config);
  return config;
};
