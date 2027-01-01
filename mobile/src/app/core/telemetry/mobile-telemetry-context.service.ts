import { Injectable } from '@angular/core';
import { Capacitor } from '@capacitor/core';
import { environment } from '../../../environments/environment';
import { DeviceIdentityService } from '../services/device-identity.service';

const FALLBACK_DEVICE_ID_KEY = 'elykia_mobile_telemetry_device_id';

@Injectable({ providedIn: 'root' })
export class MobileTelemetryContextService {
  readonly sessionId: string;
  readonly platform: string;
  readonly appVersion: string;

  private deviceId: string;
  private username: string | null = null;
  private actorProfil: string | null = null;
  private currentScreen: string | null = null;

  constructor(private readonly deviceIdentityService: DeviceIdentityService) {
    this.sessionId = this.createUuid();
    this.platform = Capacitor.getPlatform();
    this.appVersion = environment.version;
    this.deviceId =
      this.deviceIdentityService?.getCachedDeviceId?.() || this.loadOrCreateFallbackDeviceId();
  }

  async refreshDeviceId(): Promise<void> {
    try {
      const identity = await this.deviceIdentityService?.getDeviceIdentity?.();
      if (identity?.deviceId) {
        this.deviceId = identity.deviceId;
      }
    } catch {
      // keep fallback deviceId
    }
  }

  getDeviceId(): string {
    return this.deviceIdentityService?.getCachedDeviceId?.() || this.deviceId;
  }

  setUser(username: string | null, actorProfil: string | null): void {
    this.username = username ? username.trim() : null;
    this.actorProfil = actorProfil ? actorProfil.trim() : null;
  }

  clearUser(): void {
    this.username = null;
    this.actorProfil = null;
  }

  getUsername(): string | null {
    return this.username;
  }

  getActorProfil(): string | null {
    return this.actorProfil;
  }

  setScreen(screen: string | null): void {
    this.currentScreen = screen;
  }

  getScreen(): string | null {
    return this.currentScreen;
  }

  isOffline(): boolean {
    if (typeof navigator !== 'undefined' && typeof navigator.onLine === 'boolean') {
      return !navigator.onLine;
    }
    return false;
  }

  createUuid(): string {
    if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
      return crypto.randomUUID();
    }
    if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') {
      const bytes = new Uint8Array(16);
      crypto.getRandomValues(bytes);
      bytes[6] = (bytes[6] & 0x0f) | 0x40;
      bytes[8] = (bytes[8] & 0x3f) | 0x80;
      const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');
      return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
    }
    throw new Error('Web Crypto API unavailable');
  }

  private loadOrCreateFallbackDeviceId(): string {
    try {
      const existing = localStorage.getItem(FALLBACK_DEVICE_ID_KEY);
      if (existing) {
        return existing;
      }
      const created = this.createUuid();
      localStorage.setItem(FALLBACK_DEVICE_ID_KEY, created);
      return created;
    } catch {
      return this.createUuid();
    }
  }
}
