import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.optimize.elykia',
  appName: 'Amenouveve-yaveh',
  webDir: 'www',
  server: {
    // Permettre les requêtes HTTP en cleartext
    cleartext: true,
    // Permettre les requêtes vers des IPs locales
    allowNavigation: [
      'http://192.168.1.*',
      'http://192.168.100.*',
      'http://localhost:*',
      'http://127.0.0.1:*'
    ]
  },
  android: {
    allowMixedContent: true,
    captureInput: true,
  },
  plugins: {
    CapacitorSQLite: {
      androidIsEncryption: false,
      iosIsEncryption: false,
    },
    CapacitorHttp: {
      enabled: true,
    },
    SystemBars: {
      insetsHandling: 'css',
      style: 'DARK',
    },
    StatusBar: {
      overlaysWebView: false,
      // Style.Dark = texte/icônes clairs (fond coloré). Ne pas combiner avec un fond blanc.
      style: 'DARK',
      backgroundColor: '#1976D2',
    },
  },
};

export default config;
