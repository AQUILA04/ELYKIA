export type AuthMode = 'JWT' | 'OAUTH2' | 'HYBRID';
export type OAuth2ProviderType = 'EXTERNAL' | 'EMBEDDED';
export type AuthSource = 'LEGACY_JWT' | 'OAUTH2_EXTERNAL' | 'OAUTH2_EMBEDDED';
export type CustomerOAuth2Policy = 'EMBEDDED_TOKEN_EXCHANGE' | 'LOCAL_PIN_COMPAT' | 'OIDC_PKCE';

export interface OAuth2ClientEndpoints {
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
}

export interface AuthClientDiscovery {
  mode: AuthMode;
  provider?: OAuth2ProviderType | null;
  legacyPasswordLoginEnabled: boolean;
  oauth2Enabled: boolean;
  customerOAuth2Policy?: CustomerOAuth2Policy;
  oauth2?: OAuth2ClientEndpoints | null;
}

export interface SessionProfileResponse {
  id: number;
  username: string;
  email: string;
  roles: string[];
  profil: string;
  agencyId?: number | null;
  deviceRestrictionActive: boolean;
  mustChangePassword: boolean;
  authSource: AuthSource;
  activeMode: AuthMode;
}

export interface OAuth2TokenResponse {
  access_token: string;
  refresh_token?: string;
  id_token?: string;
  token_type?: string;
  expires_in?: number;
  scope?: string;
}

export interface LogoutApiResponse {
  loggedOut: boolean;
  activeMode: AuthMode;
  endSessionUrl?: string | null;
}

export const DEFAULT_AUTH_DISCOVERY: AuthClientDiscovery = {
  mode: 'JWT',
  provider: null,
  legacyPasswordLoginEnabled: true,
  oauth2Enabled: false,
  oauth2: null,
};
