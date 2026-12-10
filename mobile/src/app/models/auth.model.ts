export interface User {
  id: string;
  username: string;
  email: string;
  roles: string[];
  /** User profile name from JwtResponse (e.g. PROMOTER, RECOVERY_MANAGER). */
  profil?: string;
  accessToken: string;
  refreshToken: string;
  idToken?: string;
  authMode?: 'JWT' | 'OAUTH2';
  passwordHash?: string; // For local storage
  mustChangePassword?: boolean;
  agencyId?: number;
  agencyName?: string;
}

export interface AuthResponse {
  id: string;
  username: string;
  email: string;
  roles: string[];
  profil?: string;
  tokenType: string;
  accessToken: string;
  refreshToken: string;
  idToken?: string;
  authMode?: 'JWT' | 'OAUTH2';
  deviceRestrictionActive?: boolean;
  mustChangePassword?: boolean;
  agencyId?: number;
  agencyName?: string;
}

export interface MobileAuthDiscovery {
  mode: 'JWT' | 'OAUTH2' | 'HYBRID';
  provider?: 'EXTERNAL' | 'EMBEDDED' | null;
  legacyPasswordLoginEnabled: boolean;
  oauth2Enabled: boolean;
  oauth2?: {
    issuer?: string | null;
    authorizationEndpoint?: string | null;
    tokenEndpoint?: string | null;
    endSessionEndpoint?: string | null;
    revocationEndpoint?: string | null;
    clientId: string;
    scopes: string;
    pkceRequired: boolean;
    codeChallengeMethod: string;
    responseType: string;
  } | null;
}

export const RECOVERY_MANAGER_PROFIL = 'RECOVERY_MANAGER';

export interface MobileSsoPayload {
  accessToken: string;
  refreshToken: string;
  id: string;
  username: string;
  email: string;
  roles: string[];
  profil?: string;
  mustChangePassword?: boolean;
}

export interface LoginRequest {
  username: string;
  password: string;
  deviceId?: string;
  deviceLabel?: string;
  platform?: string;
  model?: string;
  appVersion?: string;
}
