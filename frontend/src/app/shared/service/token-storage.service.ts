import { Injectable } from "@angular/core";
import { Router } from "@angular/router";
import { environment } from "@env/environment";

@Injectable({
    providedIn: 'root'
})
export class TokenStorageService {
    constructor(
        private router: Router
    ) { }

    signOut(): void {
        const prefsToKeep: Array<{ key: string; value: string }> = [];
        for (let i = 0; i < localStorage.length; i++) {
            const key = localStorage.key(i);
            if (key && key.startsWith('elykia.prefs.')) {
                const value = localStorage.getItem(key);
                if (value !== null) {
                    prefsToKeep.push({ key, value });
                }
            }
        }
        localStorage.clear();
        sessionStorage.clear();
        for (const entry of prefsToKeep) {
            localStorage.setItem(entry.key, entry.value);
        }
    }

    public saveToken(token: string): void {
        localStorage.removeItem(environment.config.authtoken);
        localStorage.setItem(environment.config.authtoken, token);
    }

    public getToken(): string | null {
        return localStorage.getItem(environment.config.authtoken);
    }

    public saveRefreshToken(refreshToken: string): void {
        localStorage.setItem('auth-refresh-token', refreshToken);
    }

    public getRefreshToken(): string | null {
        return localStorage.getItem('auth-refresh-token');
    }

    public saveIdToken(idToken: string): void {
        localStorage.setItem('auth-id-token', idToken);
    }

    public getIdToken(): string | null {
        return localStorage.getItem('auth-id-token');
    }

    public saveAuthMode(mode: 'JWT' | 'OAUTH2'): void {
        localStorage.setItem('auth-mode', mode);
    }

    public getAuthMode(): 'JWT' | 'OAUTH2' {
        return localStorage.getItem('auth-mode') === 'OAUTH2' ? 'OAUTH2' : 'JWT';
    }

    public saveUser(user: any): void {
        localStorage.removeItem(environment.config.authuser);
        localStorage.setItem(environment.config.authuser, JSON.stringify(user));
    }

    public getUser(): any {
        const user = localStorage.getItem(environment.config.authuser);
        return (user) ? JSON.parse(user) : {};
    }

    public saveAgencyId(agencyId: string): void {
        localStorage.removeItem('agencyId');
        if (agencyId) {
            localStorage.setItem('agencyId', agencyId);
        }
    }

    public getAgencyId(): string | null {
        return localStorage.getItem('agencyId');
    }

    public checkConnectedUser() {
        const token = this.getToken();
        if (token == null) {
            this.router.navigate(['/login']);
        }
    }
}
