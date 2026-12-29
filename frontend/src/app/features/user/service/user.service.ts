import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { catchError, map, Observable, throwError } from 'rxjs';
import { environment } from '@env/environment';
import { TokenStorageService } from '@shared/service/token-storage.service';
import { UserProfile } from '@shared/models/user-profile.enum';

export interface ChangePasswordRequest {
  id: number;
  username: string;
  oldPassword?: string;
  newPassword: string;
  forced?: boolean;
}

export interface User {
  id: number;
  username: string;
  email: string;
  firstname: string;
  lastname: string;
  gender: string;
  password?: string;
  phone?: string;
  profilId?: number;
  state?: 'ENABLED' | 'DISABLED' | 'DELETED';
  active?: boolean;
  profil?: { id?: number; name?: string };
  userPermissions?: Array<{ name?: string; permission?: { name?: string } } | string>;
  mobileDeviceRestrictionEnabled?: boolean;
  mustChangePassword?: boolean;
  oauth2Linked?: boolean;
  oauth2LinkedAt?: string | null;
}

@Injectable({
  providedIn: 'root'
})
export class UserService {
  private baseUrl = `${environment.apiUrl}/api/v1/users`;
  private apiurl = `${environment.apiUrl}/api/auth/signup`;
  private promotersUrl = `${environment.apiUrl}/api/v1/promoters`;
  private username: string = '';

  constructor(private http: HttpClient, private tokenStorage: TokenStorageService) { }

  setUsername(username: string): void {
    this.username = username;
  }

  getUsername(): string | null {
    return this.tokenStorage.getUser()?.username ?? localStorage.getItem('username');
  }

  hasProfile(profile: UserProfile | string): boolean {
    const user = this.tokenStorage.getUser();
    return user && user.profil === profile;
  }

  // Add a new user
  addUser(user: any): Observable<any> {
    return this.http.post(`${this.apiurl}`, user);
  }

  // Get list of users
  getUsers(): Observable<any> {
    return this.http.get(`${this.baseUrl}`);
  }
  /** Tous les utilisateurs, sans pagination (`GET /api/v1/users/all`), avec `profilName`. */
  getAllUsers(): Observable<Array<{ username: string; firstname?: string; lastname?: string; profilName?: string }>> {
    return this.http.get<any>(`${this.baseUrl}/all`).pipe(
      map(response => (Array.isArray(response?.data) ? response.data : []))
    );
  }

  getUser(pageIndex: number, pageSize: number, search: string = ''): Observable<any> {
    let params = new HttpParams()
      .set('page', pageIndex.toString())
      .set('size', pageSize.toString());
    const trimmed = search?.trim();
    if (trimmed) {
      params = params.set('search', trimmed);
    }
    return this.http.get<any>(this.baseUrl, { params });
  }

  activateUser(id: number): Observable<any> {
    return this.http.patch(`${this.baseUrl}/${id}/activate`, {});
  }

  deactivateUser(id: number): Observable<any> {
    return this.http.patch(`${this.baseUrl}/${id}/deactivate`, {});
  }

  changePassword(dto: ChangePasswordRequest): Observable<any> {
    return this.http.patch(`${this.baseUrl}/change-password`, dto);
  }

  resetPassword(userId: number, newPassword: string): Observable<any> {
    return this.http.patch(`${this.baseUrl}/${userId}/reset-password`, { newPassword });
  }

  requirePasswordChange(userId: number): Observable<any> {
    return this.http.patch(`${this.baseUrl}/${userId}/require-password-change`, {});
  }

  requirePasswordChangeBulk(userIds: number[]): Observable<any> {
    return this.http.patch(`${this.baseUrl}/require-password-change`, { userIds });
  }

  getPromoters(pageIndex: number, pageSize: number): Observable<any> {
    const url = `${this.promotersUrl}?page=${pageIndex}&size=${pageSize}`;
    return this.http.get<any>(url);
  }

  getAllPromoters(): Observable<Array<{ username: string; firstname?: string; lastname?: string }>> {
    return this.http.get<any>(`${this.promotersUrl}/all`).pipe(
      map(response => (response?.data || []) as Array<{ username: string; firstname?: string; lastname?: string }>)
    );
  }

  // Get list of profiles
  getProfiles(): Observable<any> {
    return this.http.get<any>(`${this.baseUrl}/profil/all`);

  }
  deleteUser(id: number): Observable<any> {
    const url = `${this.baseUrl}/${id}`;
    return this.http.delete(url);
  }
  getUserById(id: number): Observable<any> {
    return this.http.get<any>(`${this.baseUrl}/${id}`);
  }
  updateUser(id: number, user: any): Observable<any> {
    return this.http.put(`${this.baseUrl}/${id}`, user);
  }

  assignProfile(id: number, profilId: number): Observable<any> {
    return this.http.patch(`${this.baseUrl}/${id}/assign-profile/${profilId}`, {});
  }

  addPermission(id: number, permission: string): Observable<any> {
    return this.http.patch(`${this.baseUrl}/${id}/permissions/add?permission=${permission}`, {});
  }

  removePermission(id: number, permission: string): Observable<any> {
    return this.http.patch(`${this.baseUrl}/${id}/permissions/remove?permission=${permission}`, {});
  }

  unlinkOAuth2Identity(id: number): Observable<any> {
    return this.http.delete(`${this.baseUrl}/${id}/oauth2-link`);
  }

}
