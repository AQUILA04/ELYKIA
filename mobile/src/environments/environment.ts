// This file can be replaced during build by using the `fileReplacements` array.
// `ng build` replaces `environment.ts` with `environment.prod.ts`.
// The list of file replacements can be found in `angular.json`.

export const environment = {
  production: false,
  apiUrl: 'http://192.168.1.72:8081',//ip local
  appName: 'Amenouveve-yaveh',
  /** Libellé bandeau (DEV/TEST/…). Masqué si prod. */
  envName: 'Dev',
  telemetryEnabled: true,
  version: '3.21.1'
};

/*
 * For easier debugging in development mode, you can import the following filev
 * to ignore zone related error stack frames such as `zone.run`, `zoneDelegate.invokeTask`.
 *
 * This import should be commented out in production mode because it will have a negative impact
 * on performance if an error is thrown. apiUrl: 'http://192.168.1.77:8081',
 */
